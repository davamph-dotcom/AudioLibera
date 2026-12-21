package com.davide.audiolibera.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.davide.audiolibera.AppState
import com.davide.audiolibera.MainActivity

/**
 * Riproduzione in background con notifica da lettore musicale.
 *
 * v1.4.1 — audit "uscendo dall'app notifica/cuffie non disponibili".
 * Cause reali trovate nel codice v1.2.5–v1.4.0 e corrette qui:
 * 1. onStartCommand poteva fare shutdown() senza aver mai chiamato
 *    startForeground() (clip/selezione finita prima dell'avvio del
 *    servizio, o ACTION_STOP come primo comando): su Android 12+
 *    ForegroundServiceDidNotStartInTimeException -> servizio/processo
 *    ucciso, notifica e MediaSession sparite. Ora startForeground()
 *    è la PRIMA cosa in onStartCommand, sempre.
 * 2. PlaybackHub.play/resume avviavano l'audio PRIMA del servizio e
 *    ingoiavano in silenzio il fallimento di startForegroundService
 *    (es. anteprima async pronta mentre l'app è già in background:
 *    ForegroundServiceStartNotAllowedException): audio zombie senza
 *    notifica né controlli cuffie. Ora il servizio parte per primo;
 *    se non parte, l'audio NON parte e il log dice perché.
 * 3. Permesso POST_NOTIFICATIONS chiesto solo da alcuni percorsi
 *    (editor sì, anteprima effetti/allineamento no), in parallelo al
 *    play, callback vuota: se non ancora concesso la notifica FGS
 *    resta nascosta e nessuno la ripostava dopo la concessione.
 *    Ora ogni play/resume passa da onNeedNotificationPermission
 *    (registrato dall'editor) e alla concessione la notifica viene
 *    ripostata; stato permesso/canale loggato a ogni avvio servizio.
 * 4. MediaSession senza onSkipToNext/Previous né onMediaButtonEvent
 *    e azioni SKIP non dichiarate: doppio/triplo tocco cuffie BT
 *    (KEYCODE_MEDIA_NEXT/PREVIOUS) cadeva nel vuoto. Ora mappati a
 *    +10s/-10s, HEADSETHOOK/PLAY/PAUSE gestiti e loggati.
 * 5. Notifica senza deleteIntent: swipe via in pausa = servizio FGS
 *    zombie senza notifica e senza modo di fermarlo. Ora swipe =
 *    Stop pulito. Canale nuovo IMPORTANCE_DEFAULT silenzioso (il
 *    vecchio LOW veniva minimizzato da alcuni OEM, vivo incluso) e
 *    FOREGROUND_SERVICE_IMMEDIATE: niente notifica differita.
 * 6. AudioFocus: nuova AudioFocusRequest a ogni comando, abbandono
 *    solo dell'ultima (le altre restavano appese), risultato mai
 *    letto. Ora una sola request riusata, risultato loggato
 *    (GRANTED/DELAYED/FAILED), abbandono a pausa utente/noisy/stop,
 *    mantenuta solo per interruzione temporanea con ripresa.
 * 7. refresh() richiamava startForeground()+setMetadata() ogni
 *    500 ms: ora ticker 1 s in play / 5 s in pausa, metadata solo
 *    se cambiati, aggiornamenti notifica con notify().
 * 8. Pausa >5 min uccideva player+servizio (cuffie morte tornando
 *    dopo pochi minuti): timeout anti-zombie portato a 30 min,
 *    con notifica sempre visibile e Stop disponibile nel frattempo.
 * 9. START_STICKY riavviava un servizio vuoto dopo kill di sistema:
 *    ora START_NOT_STICKY + onTaskRemoved che riasserisce la
 *    notifica se si sta suonando/in pausa (stopWithTask=false).
 *    Niente zombie: fine riproduzione, Stop, swipe notifica o
 *    timeout in pausa chiudono servizio, sessione e focus.
 *
 * Tutte le riproduzioni (editor, Prima/Dopo, anteprime) passano da
 * [PlaybackHub]: stessa notifica, titolo dichiarato.
 */
object PlaybackHub {
    val player = PcmPlayer()
    @Volatile var title: String = "AudioLibera"; private set
    @Volatile var subtitle: String = ""; private set
    @Volatile var audio: PcmAudio? = null; private set
    @Volatile var onStateChanged: (() -> Unit)? = null
    /** Registrato dall'editor: chiede POST_NOTIFICATIONS se manca. */
    @Volatile var onNeedNotificationPermission: (() -> Unit)? = null
    /** Motivo ultima pausa: decide se il servizio abbandona il focus. */
    @Volatile var pauseReason: String = ""; private set
    /** Play richiesto, servizio avviato, player non ancora attivo. */
    @Volatile var pendingSinceMs: Long = 0L; private set

    private fun startService(ctx: Context, what: String): Boolean {
        val i = Intent(ctx, PlaybackService::class.java)
            .setAction(PlaybackService.ACTION_START)
        return runCatching {
            ContextCompat.startForegroundService(ctx.applicationContext, i)
        }.onFailure {
            AppState.addLog("Playback: ERRORE avvio servizio foreground " +
                "($what): ${it.javaClass.simpleName}: ${it.message}. " +
                "Audio NON avviato: niente riproduzione senza notifica/controlli")
        }.isSuccess
    }

    fun play(ctx: Context, audio: PcmAudio, start: Int, end: Int,
             loop: Boolean, title: String, subtitle: String): Boolean {
        onNeedNotificationPermission?.invoke()
        this.audio = audio; this.title = title; this.subtitle = subtitle
        pauseReason = ""
        pendingSinceMs = SystemClock.elapsedRealtime()
        if (!startService(ctx, "play '$title'")) {
            pendingSinceMs = 0L; onStateChanged?.invoke(); return false
        }
        runCatching {
            player.play(audio, start, end, loop) {
                pendingSinceMs = 0L
                AppState.addLog("Playback: fine riproduzione '$title'")
                onStateChanged?.invoke()
            }
        }.onFailure {
            pendingSinceMs = 0L
            AppState.addLog("Playback: ERRORE avvio player: " +
                "${it.javaClass.simpleName}: ${it.message}")
            runCatching { ctx.applicationContext.stopService(
                Intent(ctx, PlaybackService::class.java)) }
            onStateChanged?.invoke()
            return false
        }
        pendingSinceMs = 0L
        AppState.addLog("Playback: play '$title'" +
            (if (subtitle.isNotBlank()) " ($subtitle)" else "") +
            " frames $start-$end loop=$loop, servizio foreground richiesto")
        onStateChanged?.invoke()
        return true
    }

    fun pause(reason: String = "utente") {
        if (!player.active) return
        pauseReason = reason
        player.pause()
        AppState.addLog("Playback: pausa ($reason) a frame ${player.positionFrame}")
        onStateChanged?.invoke()
    }

    /**
     * [ensureService]=false quando chiamato dal servizio stesso
     * (MediaSession/notifica/focus): è già foreground, riavviarlo
     * creava solo comandi duplicati e nuove richieste di focus.
     */
    fun resume(ctx: Context, ensureService: Boolean = true): Boolean {
        if (!player.active) {
            AppState.addLog("Playback: resume ignorato, nessuna riproduzione " +
                "attiva (finita o stoppata: serve Play dall'app)")
            return false
        }
        if (player.playing) return true
        onNeedNotificationPermission?.invoke()
        if (ensureService) {
            pendingSinceMs = SystemClock.elapsedRealtime()
            if (!startService(ctx, "resume")) {
                pendingSinceMs = 0L
                AppState.addLog("Playback: resto in pausa, servizio non riavviabile")
                return false
            }
            pendingSinceMs = 0L
        }
        pauseReason = ""
        player.resume()
        AppState.addLog("Playback: ripresa da frame ${player.positionFrame}")
        onStateChanged?.invoke()
        return true
    }

    /** Riposta la notifica (es. permesso appena concesso). */
    fun reassertService(ctx: Context, why: String) {
        if (!player.active) return
        AppState.addLog("Playback: riasserisco notifica/servizio ($why)")
        startService(ctx, "reassert: $why")
        onStateChanged?.invoke()
    }

    fun stop(ctx: Context, reason: String = "utente") {
        val wasActive = player.active
        player.stop()
        pendingSinceMs = 0L; pauseReason = ""
        // stopService, non startService(ACTION_STOP): da background
        // startService lancia IllegalStateException (prima ingoiata
        // in silenzio) e se il servizio non gira ne creava uno vuoto.
        runCatching {
            ctx.applicationContext.stopService(
                Intent(ctx, PlaybackService::class.java))
        }.onFailure {
            AppState.addLog("Playback: stopService fallito: ${it.message}")
        }
        if (wasActive) AppState.addLog("Playback: stop ($reason)")
        onStateChanged?.invoke()
    }

    fun seekFrame(frame: Int) {
        val a = audio ?: return
        if (!player.active) {
            AppState.addLog("Playback: seek ignorato, player non attivo"); return
        }
        val lo = player.rangeStartFrame
        val hi = maxOf(lo, player.rangeEndFrame)
        // Mai esattamente a fine range: lì il worker chiude subito e
        // un +10s vicino alla fine sembrerebbe uno stop.
        val target = frame.coerceIn(lo, if (hi > lo) hi - 1 else hi)
            .coerceIn(0, maxOf(0, a.frames - 1))
        player.seek(target)
        onStateChanged?.invoke()
    }

    fun seekBySeconds(sec: Double) {
        val a = audio ?: return
        if (!player.active) {
            AppState.addLog("Playback: seek ${sec}s ignorato, player non attivo")
            return
        }
        AppState.addLog("Playback: seek ${if (sec >= 0) "+" else ""}${sec}s " +
            "da frame ${player.positionFrame}")
        seekFrame(player.positionFrame + (sec * a.sampleRate).toInt())
    }

    fun setLoop(loop: Boolean) { player.setLoop(loop); onStateChanged?.invoke() }
}

class PlaybackService : Service() {
    companion object {
        const val ACTION_START = "com.davide.audiolibera.PLAYBACK_START"
        const val ACTION_TOGGLE = "com.davide.audiolibera.PLAYBACK_TOGGLE"
        const val ACTION_PAUSE = "com.davide.audiolibera.PLAYBACK_PAUSE"
        const val ACTION_STOP = "com.davide.audiolibera.PLAYBACK_STOP"
        const val ACTION_REW = "com.davide.audiolibera.PLAYBACK_REW"
        const val ACTION_FF = "com.davide.audiolibera.PLAYBACK_FF"
        // v2: IMPORTANCE_DEFAULT silenzioso. Il canale v1 LOW, già
        // creato sul telefono, non è modificabile da codice e su
        // alcuni OEM la notifica finiva minimizzata/invisibile.
        private const val CHANNEL = "riproduzione_v2"
        private const val OLD_CHANNEL = "riproduzione"
        private const val NOTIF_ID = 42
        private const val PAUSED_TIMEOUT_MS = 30 * 60 * 1000L
        private const val PENDING_GRACE_MS = 3_000L
    }

    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pausedSince = 0L
    private var resumeOnFocusGain = false
    private var focusRequest: AudioFocusRequest? = null
    private var focusHeld = false
    private var foregroundStarted = false
    private var shuttingDown = false
    private var lastNotifSecond = -1L
    private var lastNotifPlaying: Boolean? = null
    private var lastMetadataKey = ""
    private var notifErrorLogged = false
    private val stateCallback: () -> Unit = { handler.post { refresh() } }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                focusHeld = false; resumeOnFocusGain = false
                AppState.addLog("AudioFocus: perso definitivamente, pausa")
                if (PlaybackHub.player.playing) PlaybackHub.pause("audiofocus-loss")
                refresh()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnFocusGain = PlaybackHub.player.playing
                AppState.addLog("AudioFocus: interruzione temporanea " +
                    "(chiamata/altra app), pausa con ripresa automatica=" +
                    resumeOnFocusGain)
                if (PlaybackHub.player.playing)
                    PlaybackHub.pause("audiofocus-transient")
                refresh()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                PlaybackHub.player.setVolume(0.2f)
                AppState.addLog("AudioFocus: ducking volume 20%")
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                focusHeld = true
                PlaybackHub.player.setVolume(1f)
                AppState.addLog("AudioFocus: riacquistato")
                if (resumeOnFocusGain && PlaybackHub.player.paused) {
                    resumeOnFocusGain = false
                    PlaybackHub.resume(this, ensureService = false)
                }
                refresh()
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            AppState.addLog("Audio: ACTION_AUDIO_BECOMING_NOISY " +
                "(cuffie/BT scollegate), playing=${PlaybackHub.player.playing}")
            resumeOnFocusGain = false
            if (PlaybackHub.player.playing) {
                PlaybackHub.pause("cuffie scollegate")
                refresh()
            }
        }
    }

    // Alcuni BT si scollegano senza emettere BECOMING_NOISY.
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            val gone = removed.filter {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_HDMI
            }
            if (gone.isEmpty()) return
            AppState.addLog("Audio: dispositivo uscita rimosso " +
                gone.joinToString { "tipo ${it.type}" } +
                ", playing=${PlaybackHub.player.playing}")
            resumeOnFocusGain = false
            if (PlaybackHub.player.playing) {
                PlaybackHub.pause("dispositivo scollegato")
                handler.post { refresh() }
            }
        }
    }

    private fun pendingRecent(): Boolean {
        val since = PlaybackHub.pendingSinceMs
        return since != 0L &&
            SystemClock.elapsedRealtime() - since < PENDING_GRACE_MS
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (shuttingDown) return
            val p = PlaybackHub.player
            if (!p.active) {
                if (pendingRecent()) { handler.postDelayed(this, 250); return }
                AppState.addLog("PlaybackService: player non attivo, " +
                    "chiudo servizio (niente zombie)")
                shutdown("player non attivo"); return
            }
            if (p.paused) {
                if (pausedSince == 0L) pausedSince = System.currentTimeMillis()
                else if (System.currentTimeMillis() - pausedSince >
                        PAUSED_TIMEOUT_MS) {
                    AppState.addLog("PlaybackService: pausa >30 min, " +
                        "stop e chiudo servizio (niente zombie)")
                    PlaybackHub.player.stop()
                    shutdown("timeout pausa"); return
                }
            } else pausedSince = 0L
            refresh()
            handler.postDelayed(this, if (p.playing) 1_000 else 5_000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,
            "Riproduzione AudioLibera", NotificationManager.IMPORTANCE_DEFAULT)
            .apply {
                description = "Controlli di riproduzione come lettore musicale"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
        runCatching { nm.deleteNotificationChannel(OLD_CHANNEL) }
        val perm = if (Build.VERSION.SDK_INT >= 33)
            ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        else true
        AppState.addLog("PlaybackService: creato (Android SDK " +
            "${Build.VERSION.SDK_INT}, targetSdk 35) permessoNotifiche=" +
            (if (Build.VERSION.SDK_INT >= 33) perm.toString() else "n/a") +
            " notificheAttive=${nm.areNotificationsEnabled()} " +
            "canaleImportance=${nm.getNotificationChannel(CHANNEL)?.importance}" +
            if (!perm || !nm.areNotificationsEnabled())
                " — ATTENZIONE: notifica/lockscreen possono non vedersi " +
                "finché il permesso non è concesso in Impostazioni app"
            else "")
        val s = MediaSession(this, "AudioLibera")
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                AppState.addLog("MediaSession: onPlay (cuffie/lockscreen)")
                resumeOnFocusGain = false
                if (requestFocus() == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                    resumeOnFocusGain = true
                    AppState.addLog("MediaSession: focus in attesa, " +
                        "riprendo appena concesso")
                } else PlaybackHub.resume(this@PlaybackService,
                    ensureService = false)
                refresh()
            }
            override fun onPause() {
                AppState.addLog("MediaSession: onPause (cuffie/lockscreen)")
                resumeOnFocusGain = false
                PlaybackHub.pause("cuffie/lockscreen")
                abandonFocus("pausa cuffie/lockscreen")
                refresh()
            }
            override fun onStop() {
                AppState.addLog("MediaSession: onStop")
                PlaybackHub.player.stop(); shutdown("MediaSession stop")
            }
            override fun onSeekTo(pos: Long) {
                val a = PlaybackHub.audio ?: return
                AppState.addLog("MediaSession: onSeekTo ${pos}ms")
                PlaybackHub.seekFrame((pos * a.sampleRate / 1000).toInt())
                refresh()
            }
            override fun onFastForward() {
                AppState.addLog("MediaSession: onFastForward (+10s)")
                PlaybackHub.seekBySeconds(10.0); refresh()
            }
            override fun onRewind() {
                AppState.addLog("MediaSession: onRewind (-10s)")
                PlaybackHub.seekBySeconds(-10.0); refresh()
            }
            // Doppio/triplo tocco cuffie BT: senza questi cadeva nel vuoto.
            override fun onSkipToNext() {
                AppState.addLog("MediaSession: onSkipToNext -> +10s")
                PlaybackHub.seekBySeconds(10.0); refresh()
            }
            override fun onSkipToPrevious() {
                AppState.addLog("MediaSession: onSkipToPrevious -> -10s")
                PlaybackHub.seekBySeconds(-10.0); refresh()
            }
            override fun onMediaButtonEvent(intent: Intent): Boolean {
                val key: KeyEvent? = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT,
                        KeyEvent::class.java)
                else {
                    @Suppress("DEPRECATION")
                    val v = intent.getParcelableExtra(
                        Intent.EXTRA_KEY_EVENT) as? KeyEvent
                    v
                }
                if (key == null || key.action != KeyEvent.ACTION_DOWN ||
                    key.repeatCount != 0) return false
                AppState.addLog("MediaSession: media button keyCode=" +
                    "${key.keyCode} playing=${PlaybackHub.player.playing} " +
                    "paused=${PlaybackHub.player.paused}")
                when (key.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY -> onPlay()
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> onPause()
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK ->
                        if (PlaybackHub.player.playing) onPause() else onPlay()
                    KeyEvent.KEYCODE_MEDIA_NEXT,
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> onSkipToNext()
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    KeyEvent.KEYCODE_MEDIA_REWIND -> onSkipToPrevious()
                    KeyEvent.KEYCODE_MEDIA_STOP -> onStop()
                    else -> return false
                }
                return true
            }
        }, handler)
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
        s.setSessionActivity(open)
        s.isActive = true
        session = s
        PlaybackHub.onStateChanged = stateCallback
        runCatching {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(noisyReceiver, filter,
                    Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(noisyReceiver, filter)
        }.onFailure {
            AppState.addLog("PlaybackService: receiver noisy NON " +
                "registrato: ${it.javaClass.simpleName}: ${it.message}")
        }
        runCatching {
            getSystemService(AudioManager::class.java)
                .registerAudioDeviceCallback(deviceCallback, handler)
        }.onFailure {
            AppState.addLog("PlaybackService: device callback NON " +
                "registrato: ${it.message}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int,
                                startId: Int): Int {
        shuttingDown = false
        // PRIMA cosa, sempre: chi ci ha avviato con
        // startForegroundService pretende startForeground() entro
        // pochi secondi, anche se poi chiudiamo subito (clip già
        // finita, ACTION_STOP, riavvio di sistema senza audio).
        startForegroundWith(buildNotification())
        val p = PlaybackHub.player
        AppState.addLog("PlaybackService: onStartCommand " +
            "action=${intent?.action ?: "null (riavvio sistema)"} " +
            "playing=${p.playing} paused=${p.paused} active=${p.active}")
        when (intent?.action) {
            ACTION_STOP -> {
                AppState.addLog("PlaybackService: Stop da notifica")
                PlaybackHub.player.stop()
                shutdown("stop da notifica")
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> if (p.playing) {
                resumeOnFocusGain = false
                PlaybackHub.pause("notifica")
                abandonFocus("pausa da notifica")
            } else if (p.paused) {
                if (requestFocus() ==
                        AudioManager.AUDIOFOCUS_REQUEST_DELAYED)
                    resumeOnFocusGain = true
                else PlaybackHub.resume(this, ensureService = false)
            } else AppState.addLog("PlaybackService: toggle ignorato, " +
                "player non attivo")
            ACTION_PAUSE -> {
                resumeOnFocusGain = false
                PlaybackHub.pause("notifica")
                abandonFocus("pausa da notifica")
            }
            ACTION_REW -> PlaybackHub.seekBySeconds(-10.0)
            ACTION_FF -> PlaybackHub.seekBySeconds(10.0)
            else -> if (p.playing &&
                    requestFocus() ==
                        AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                // Play partito durante chiamata: aspetta il focus.
                resumeOnFocusGain = true
                PlaybackHub.pause("audiofocus-transient")
                AppState.addLog("PlaybackService: focus in attesa, " +
                    "pausa fino a concessione")
            }
        }
        if (!p.active && !pendingRecent()) {
            AppState.addLog("PlaybackService: nessuna riproduzione " +
                "attiva, chiudo subito (niente zombie)")
            shutdown("nessuna riproduzione attiva")
            return START_NOT_STICKY
        }
        handler.removeCallbacks(ticker); handler.post(ticker)
        refresh()
        // NOT_STICKY: l'audio PCM vive in memoria, un riavvio di
        // sistema del servizio vuoto non potrebbe riprendere nulla.
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = PlaybackHub.player
        AppState.addLog("PlaybackService: task rimossa dai recenti, " +
            "playing=${p.playing} paused=${p.paused} — " +
            if (p.active) "riproduzione e notifica restano"
            else "nessuna riproduzione, chiudo")
        if (p.active) {
            startForegroundWith(buildNotification())
            refresh()
        } else shutdown("task rimossa senza riproduzione")
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        AppState.addLog("PlaybackService: distrutto, notifica e " +
            "MediaSession rimosse")
        handler.removeCallbacks(ticker)
        runCatching { unregisterReceiver(noisyReceiver) }
        runCatching {
            getSystemService(AudioManager::class.java)
                .unregisterAudioDeviceCallback(deviceCallback)
        }
        abandonFocus("servizio distrutto")
        session?.isActive = false
        session?.release(); session = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        }
        foregroundStarted = false
        if (PlaybackHub.onStateChanged === stateCallback)
            PlaybackHub.onStateChanged = null
        super.onDestroy()
    }

    private fun shutdown(reason: String) {
        if (shuttingDown) return
        shuttingDown = true
        AppState.addLog("PlaybackService: shutdown ($reason)")
        handler.removeCallbacks(ticker)
        abandonFocus("shutdown: $reason")
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        }
        foregroundStarted = false
        stopSelf()
    }

    private fun requestFocus(): Int {
        if (focusHeld) return AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        val am = getSystemService(AudioManager::class.java)
        // Una sola request riusata: prima ne nasceva una a ogni
        // comando e l'abbandono ne chiudeva solo una.
        val req = focusRequest ?: AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener(focusListener, handler)
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(true)
            .build().also { focusRequest = it }
        val r = am.requestAudioFocus(req)
        focusHeld = r != AudioManager.AUDIOFOCUS_REQUEST_FAILED
        AppState.addLog("AudioFocus: richiesta -> " + when (r) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "GRANTED"
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED ->
                "DELAYED (in attesa, es. chiamata in corso)"
            else -> "FAILED (altra app/chiamata ha la precedenza)"
        })
        return r
    }

    private fun abandonFocus(reason: String) {
        val req = focusRequest ?: return
        if (!focusHeld) return
        focusHeld = false
        runCatching { getSystemService(AudioManager::class.java)
            .abandonAudioFocusRequest(req) }
        PlaybackHub.player.setVolume(1f)
        AppState.addLog("AudioFocus: abbandonato ($reason)")
    }

    private fun startForegroundWith(n: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else startForeground(NOTIF_ID, n)
            foregroundStarted = true
        }.onFailure {
            foregroundStarted = false
            AppState.addLog("PlaybackService: ERRORE startForeground " +
                "(mediaPlayback): ${it.javaClass.simpleName}: " +
                "${it.message} — notifica/controlli potrebbero mancare")
        }
    }

    private fun actionIntent(action: String, code: Int): PendingIntent =
        PendingIntent.getService(this, code,
            Intent(this, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun fmtMs(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun buildNotification(): Notification {
        val p = PlaybackHub.player
        val a = PlaybackHub.audio
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
        val playing = p.playing
        val posMs = if (a != null && a.sampleRate > 0)
            p.positionFrame * 1000L / a.sampleRate else 0L
        val durMs = if (a != null && a.sampleRate > 0)
            a.frames * 1000L / a.sampleRate else 0L
        val stateText = (if (playing) "In riproduzione" else "In pausa") +
            if (durMs > 0) " · ${fmtMs(posMs)} / ${fmtMs(durMs)}" else ""
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (playing) android.R.drawable.ic_media_pause
                          else android.R.drawable.ic_media_play)
            .setContentTitle(PlaybackHub.title)
            .setContentText(PlaybackHub.subtitle.ifBlank { stateText })
            .setSubText(if (PlaybackHub.subtitle.isNotBlank())
                stateText else null)
            .setContentIntent(open)
            // Swipe via la notifica = Stop pulito, mai zombie FGS
            // senza notifica né modo di fermarlo.
            .setDeleteIntent(actionIntent(ACTION_STOP, 5))
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .addAction(Notification.Action.Builder(
                android.R.drawable.ic_media_rew, "-10s",
                actionIntent(ACTION_REW, 1)).build())
            .addAction(Notification.Action.Builder(
                if (playing) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play,
                if (playing) "Pausa" else "Play",
                actionIntent(ACTION_TOGGLE, 2)).build())
            .addAction(Notification.Action.Builder(
                android.R.drawable.ic_media_ff, "+10s",
                actionIntent(ACTION_FF, 3)).build())
            .addAction(Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel, "Stop",
                actionIntent(ACTION_STOP, 4)).build())
            .setStyle(Notification.MediaStyle()
                .setMediaSession(session?.sessionToken)
                .setShowActionsInCompactView(0, 1, 2))
        if (Build.VERSION.SDK_INT >= 31) {
            // Niente notifica FGS differita uscendo dall'app.
            b.setForegroundServiceBehavior(
                Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return b.build()
    }

    private fun refresh() {
        if (shuttingDown) return
        val p = PlaybackHub.player
        val a = PlaybackHub.audio
        if (!p.active) {
            if (pendingRecent() || a == null) return
            shutdown("refresh: player non attivo")
            return
        }
        if (a == null) return
        if (session?.isActive == false) {
            session?.isActive = true
            AppState.addLog("MediaSession: riattivata in refresh")
        }
        // Pausa voluta dall'utente/cuffie: rilascia il focus, così
        // altre app possono suonare. Pausa da interruzione
        // temporanea: focus mantenuto per la ripresa automatica.
        if (p.paused && PlaybackHub.pauseReason != "audiofocus-transient" &&
                PlaybackHub.pauseReason != "audiofocus-loss")
            abandonFocus("pausa: ${PlaybackHub.pauseReason}")
        val posMs = p.positionFrame * 1000L / a.sampleRate
        val durMs = a.frames * 1000L / a.sampleRate
        val metaKey = "${PlaybackHub.title}|${PlaybackHub.subtitle}|$durMs"
        if (metaKey != lastMetadataKey) {
            lastMetadataKey = metaKey
            session?.setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, PlaybackHub.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,
                    PlaybackHub.subtitle.ifBlank { "AudioLibera" })
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "AudioLibera")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durMs)
                .build())
        }
        val state = when {
            p.playing -> PlaybackState.STATE_PLAYING
            p.paused -> PlaybackState.STATE_PAUSED
            else -> PlaybackState.STATE_STOPPED
        }
        session?.setPlaybackState(PlaybackState.Builder()
            .setState(state, posMs, if (p.playing) 1f else 0f)
            .setActions(PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_FAST_FORWARD or
                PlaybackState.ACTION_REWIND or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .build())
        val sec = posMs / 1000
        if (sec != lastNotifSecond || p.playing != lastNotifPlaying) {
            lastNotifSecond = sec; lastNotifPlaying = p.playing
            if (foregroundStarted) {
                runCatching {
                    getSystemService(NotificationManager::class.java)
                        .notify(NOTIF_ID, buildNotification())
                }.onFailure {
                    if (!notifErrorLogged) {
                        notifErrorLogged = true
                        AppState.addLog("PlaybackService: ERRORE " +
                            "aggiornamento notifica: " +
                            "${it.javaClass.simpleName}: ${it.message}")
                    }
                }
            } else startForegroundWith(buildNotification())
        }
    }
}
