package com.davide.audiolibera.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.davide.audiolibera.AppState
import com.davide.audiolibera.MainActivity
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Registrazione in background (v1.4.1).
 *
 * Diagnosi del difetto "esco dall'app, la registrazione continua ma
 * e' silenziosa": MicRecorder viveva in un remember() dell'editor,
 * senza foreground service microfono, senza audio focus e senza
 * wake lock. RECORD_AUDIO e' un permesso while-in-use: appena l'app
 * va in background Android silenzia l'ingresso (frame di silenzio,
 * nessun errore) a meno che un FGS di tipo microphone, avviato da
 * foreground con permesso gia' concesso, non tenga viva la sessione.
 * In piu' i chunk stavano solo in RAM: swipe dai recenti/processo
 * ucciso = registrazione persa, e rientrando l'editor ripartiva
 * vuoto senza sapere nulla della sessione.
 *
 * Ora [RecordingHub] possiede il MicRecorder fuori dalla UI (come
 * PlaybackHub per il player) e [RecordingService] e' un FGS
 * separato di tipo microphone (separato da PlaybackService: si puo'
 * registrare sopra una base in riproduzione, due notifiche, due
 * tipi FGS). Sequenza obbligata Android 14+/targetSdk 35:
 * permesso RECORD_AUDIO concesso -> startForegroundService da UI in
 * foreground -> startForeground(type=microphone) PRIMA di
 * AudioRecord.startRecording(). Se il servizio non parte, il
 * microfono NON parte: niente registrazione silenziosa zombie.
 * L'indicatore microfono di sistema (pallino verde Android 12+,
 * voce nel pannello privacy) e' automatico con FGS microphone.
 *
 * Stop (editor o notifica) salva sempre il progetto autosave su
 * disco prima di chiudere il servizio: anche stoppando da notifica
 * con app chiusa, rientrando l'editor carica il risultato (o lo
 * trova in Progetti recenti). I campioni vanno su disco durante la
 * registrazione (vedi MicRecorder.sinkDir): niente OOM su registrazioni
 * lunghe, recupero se il processo viene ucciso.
 */
object RecordingHub {
    val recorder = MicRecorder()

    @Volatile var pendingSinceMs = 0L; private set
    @Volatile var stopping = false; private set
    @Volatile var pauseReason = ""; private set
    /** Registrato dal servizio: aggiorna notifica a ogni cambio. */
    @Volatile var onStateChanged: (() -> Unit)? = null

    private var pendingConfig: RecorderConfig? = null
    private var appContext: Context? = null
    private var focusRequest: AudioFocusRequest? = null
    @Volatile private var focusHeld = false
    private var resumeOnFocusGain = false
    private var autoPausedByFocus = false
    private var autoPausedBySilence = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    data class FinishedRecording(
        val audio: PcmAudio?, val clippedSamples: Int,
        val safetyAvailable: Boolean,
    )
    private var finished: FinishedRecording? = null
    @Volatile private var finishedReady = false
    @Volatile private var lastError: String? = null

    /** Sessione viva in qualsiasi fase (avvio/registra/pausa/salva). */
    val sessionActive: Boolean
        get() = pendingConfig != null || recorder.recording || stopping

    fun consumeFinished(): FinishedRecording? {
        if (!finishedReady) return null
        finishedReady = false
        val f = finished; finished = null
        return f
    }

    fun consumeError(): String? {
        val e = lastError; lastError = null; return e
    }

    private fun fail(msg: String) {
        lastError = msg
        AppState.addLog("Registrazione: $msg")
        onStateChanged?.invoke()
    }

    /**
     * Avvio da UI in foreground (obbligatorio per FGS microphone
     * while-in-use). Il microfono parte solo in [beginFromService],
     * dopo startForeground: se il servizio non parte, niente audio.
     */
    fun start(ctx: Context, cfg: RecorderConfig): Boolean {
        if (sessionActive) {
            AppState.addLog("Registrazione: avvio ignorato, sessione " +
                "gia' attiva (recording=${recorder.recording} " +
                "paused=${recorder.paused} stopping=$stopping)")
            return false
        }
        if (ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED) {
            fail("permesso microfono non concesso, registrazione " +
                "non avviata (Android 14+ lo esige anche per il " +
                "foreground service microphone)")
            return false
        }
        if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx,
                    Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED) {
            AppState.addLog("Registrazione: permesso notifiche NON " +
                "concesso: la registrazione parte e l'indicatore " +
                "microfono di sistema si vede, ma la notifica con " +
                "Pausa/Stop puo' restare nascosta finche' non lo " +
                "concedi in Impostazioni app > AudioLibera > Notifiche")
        }
        if (recorder.monitoring) recorder.stopMonitor()
        appContext = ctx.applicationContext
        recorder.onEvent = { AppState.addLog(it) }
        recorder.sinkDir = File(ctx.filesDir, "recording-current")
        pendingConfig = cfg
        pendingSinceMs = SystemClock.elapsedRealtime()
        pauseReason = ""; resumeOnFocusGain = false
        autoPausedByFocus = false; autoPausedBySilence = false
        val i = Intent(ctx, RecordingService::class.java)
            .setAction(RecordingService.ACTION_START)
        val ok = runCatching {
            ContextCompat.startForegroundService(ctx.applicationContext, i)
        }.onFailure {
            pendingConfig = null; pendingSinceMs = 0L
            fail("ERRORE avvio servizio foreground microfono: " +
                "${it.javaClass.simpleName}: ${it.message}. " +
                "Microfono NON avviato: niente registrazione " +
                "silenziosa senza notifica")
        }.isSuccess
        if (ok) AppState.addLog("Registrazione: servizio foreground " +
            "microfono richiesto, avvio microfono dopo startForeground")
        onStateChanged?.invoke()
        return ok
    }

    /** Chiamata dal servizio DOPO startForeground(microphone). */
    fun beginFromService(ctx: Context): Boolean {
        val cfg = pendingConfig ?: return false
        pendingConfig = null; pendingSinceMs = 0L
        appContext = ctx.applicationContext
        if (!recorder.start(ctx, cfg, monitorOnly = false)) {
            fail("microfono non avviabile: controlla permesso e " +
                "dispositivo scelto (sorgente/formato non supportati)")
            return false
        }
        acquireWakeLock()
        requestFocusUnlessPlayback("avvio registrazione")
        registerRecordingCallback()
        AppState.addLog("Registrazione: AVVIATA in background-ready: " +
            "ingresso ${recorder.routedDevice}, formato " +
            "${recorder.formatUsed}, sorgente ${recorder.sourceUsed}, " +
            "sessionId=${recorder.audioSessionId}. Uscendo dall'app " +
            "continua: controlli Pausa/Riprendi/Stop in notifica")
        onStateChanged?.invoke()
        return true
    }

    fun pause(reason: String = "utente") {
        if (!recorder.recording || recorder.paused || stopping) return
        if (!recorder.pause(discardOnly = false)) return
        pauseReason = reason
        resumeOnFocusGain = false
        autoPausedByFocus = false; autoPausedBySilence = false
        // In pausa utente il microfono e' fermo: focus e wake lock
        // rilasciati, altre app possono suonare, niente batteria.
        abandonFocus("pausa utente")
        releaseWakeLock()
        AppState.addLog("Registrazione: in pausa ($reason) a " +
            "${fmtDur(recorder.recordedDurationSec)} registrati; " +
            "notifica resta con Riprendi/Stop")
        onStateChanged?.invoke()
    }

    fun resume(reason: String = "utente") {
        if (!recorder.recording || !recorder.paused || stopping) return
        val focus = requestFocusUnlessPlayback("ripresa registrazione")
        if (focus == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
            resumeOnFocusGain = true; autoPausedByFocus = true
            AppState.addLog("Registrazione: focus in attesa " +
                "(chiamata/altra app), riprendo appena concesso")
            onStateChanged?.invoke(); return
        }
        if (focus == AudioManager.AUDIOFOCUS_REQUEST_FAILED) {
            fail("ripresa rimandata: un'altra app/chiamata ha la " +
                "precedenza audio, riprova da notifica")
            return
        }
        if (!recorder.resume()) {
            fail("ripresa fallita: il microfono non riparte, resto " +
                "in pausa (Stop salva comunque il registrato)")
            return
        }
        pauseReason = ""; resumeOnFocusGain = false
        autoPausedByFocus = false; autoPausedBySilence = false
        acquireWakeLock()
        AppState.addLog("Registrazione: ripresa ($reason) da " +
            fmtDur(recorder.recordedDurationSec))
        onStateChanged?.invoke()
    }

    /**
     * Stop con salvataggio progetto, da editor o notifica, anche con
     * UI chiusa. Asincrono: assemblare+scrivere una registrazione
     * lunga sul main thread bloccherebbe notifica e app.
     */
    fun requestStop(ctx: Context, reason: String) {
        if (stopping) return
        if (pendingConfig != null && !recorder.recording) {
            pendingConfig = null; pendingSinceMs = 0L
            AppState.addLog("Registrazione: stop prima dell'avvio " +
                "microfono ($reason), sessione annullata")
            stopService(ctx); onStateChanged?.invoke(); return
        }
        if (!recorder.recording && recorder.fatalError == null &&
                recorder.recordedFrames == 0L) {
            AppState.addLog("Registrazione: stop ignorato, nessuna " +
                "sessione attiva ($reason)")
            stopService(ctx); return
        }
        stopping = true
        val app = ctx.applicationContext.also { appContext = it }
        AppState.addLog("Registrazione: stop ($reason) a " +
            "${fmtDur(recorder.recordedDurationSec)}, salvo progetto")
        onStateChanged?.invoke()
        thread(name = "audiolibera-rec-save") {
            val rec = runCatching { recorder.stop("Registrazione") }
                .onFailure {
                    AppState.addLog("Registrazione: ERRORE stop: " +
                        "${it.javaClass.simpleName}: ${it.message}")
                }.getOrNull()
            if (rec != null) {
                runCatching { saveProject(app, rec, "autosave") }
                    .onSuccess {
                        AppState.addLog("Registrazione: progetto " +
                            "autosave salvato (${rec.frames} frame, " +
                            "${fmtDur(rec.durationSec)}, " +
                            "${rec.sampleRate} Hz, ${rec.channels} " +
                            "canali), lo trovi in Progetti recenti")
                    }
                    .onFailure {
                        lastError = "Registrazione fermata ma " +
                            "salvataggio progetto fallito: ${it.message}"
                        AppState.addLog("Registrazione: $lastError")
                    }
            } else {
                AppState.addLog("Registrazione: vuota, niente da salvare")
            }
            finished = FinishedRecording(rec, recorder.clippedSamples,
                recorder.hasSafetyTrack)
            finishedReady = true
            stopping = false; pauseReason = ""
            resumeOnFocusGain = false
            autoPausedByFocus = false; autoPausedBySilence = false
            abandonFocus("stop registrazione")
            releaseWakeLock()
            unregisterRecordingCallback()
            // Il servizio si chiude da solo dal ticker vedendo
            // sessionActive=false; il risultato resta qui per l'editor.
            onStateChanged?.invoke()
        }
    }

    /** Errore fatale lettura/disco: salva il parziale, niente zombie. */
    fun checkHealth(ctx: Context) {
        val err = recorder.fatalError ?: return
        if (stopping || pendingConfig != null) return
        AppState.addLog("Registrazione: errore fatale rilevato " +
            "($err), salvo il parziale registrato finora")
        lastError = "Registrazione interrotta: $err. " +
            "Salvo quanto registrato finora"
        requestStop(ctx, "errore microfono/disco")
    }

    /** Riposta servizio/notifica (permesso concesso, rientro UI). */
    fun reassert(ctx: Context, why: String) {
        if (!sessionActive) return
        AppState.addLog("Registrazione: riasserisco notifica/servizio ($why)")
        runCatching {
            ContextCompat.startForegroundService(ctx.applicationContext,
                Intent(ctx, RecordingService::class.java)
                    .setAction(RecordingService.ACTION_REFRESH))
        }.onFailure {
            AppState.addLog("Registrazione: reassert fallito: " +
                "${it.javaClass.simpleName}: ${it.message} (la " +
                "registrazione continua comunque nel servizio)")
        }
    }

    /**
     * Recupero dopo kill del processo durante la registrazione:
     * state.txt=recording + audio.f32 su disco. Da chiamare
     * dall'editor all'ingresso, solo se nessuna sessione e' viva.
     */
    fun checkOrphan(ctx: Context): PcmAudio? {
        if (sessionActive) return null
        val dir = File(ctx.filesDir, "recording-current")
        val state = runCatching { File(dir, "state.txt").readText().trim() }
            .getOrNull()
        if (state != "recording") return null
        val meta = runCatching { File(dir, "meta.txt").readLines() }
            .getOrNull() ?: return null
        val sr = meta.getOrNull(1)?.toIntOrNull() ?: return null
        val ch = meta.getOrNull(2)?.toIntOrNull() ?: return null
        val file = File(dir, "audio.f32")
        if (!file.exists() || file.length() < 4) return null
        val bytes = file.readBytes()
        val usable = bytes.size - (bytes.size % (4 * ch))
        if (usable <= 0) return null
        val fb = ByteBuffer.wrap(bytes, 0, usable)
            .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val data = FloatArray(fb.remaining()).also { fb.get(it) }
        runCatching { File(dir, "state.txt").writeText("stopped") }
        val audio = PcmAudio("Registrazione recuperata", sr, ch, data)
        AppState.addLog("Registrazione: RECUPERATA dopo chiusura " +
            "forzata del processo: ${fmtDur(audio.durationSec)}, " +
            "$sr Hz, $ch canali (ultimi ~5 s possono mancare)")
        return audio
    }

    private fun stopService(ctx: Context) {
        runCatching {
            ctx.applicationContext.stopService(
                Intent(ctx, RecordingService::class.java))
        }
    }

    // ---- Audio focus ----
    // Se la base sta suonando nella stessa app (registrare sopra la
    // base) NON chiediamo focus: la richiesta farebbe mettere in
    // pausa PlaybackService. Le interruzioni che sottraggono il
    // microfono le intercetta comunque il recording callback
    // (isClientSilenced). Senza base, GAIN_TRANSIENT mette in pausa
    // la musica di altre app finche' registri.
    private fun requestFocusUnlessPlayback(why: String): Int {
        if (PlaybackHub.player.playing) {
            AppState.addLog("AudioFocus registrazione: non richiesto " +
                "($why), base in riproduzione nella stessa app: " +
                "interruzioni microfono via recording callback")
            return AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        if (focusHeld) return AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        val ctx = appContext ?: return AudioManager.AUDIOFOCUS_REQUEST_FAILED
        val am = ctx.getSystemService(AudioManager::class.java)
        val req = focusRequest ?: AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener(focusListener, mainHandler)
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(true)
            .build().also { focusRequest = it }
        val r = am.requestAudioFocus(req)
        focusHeld = r != AudioManager.AUDIOFOCUS_REQUEST_FAILED
        AppState.addLog("AudioFocus registrazione: richiesta ($why) -> " +
            when (r) {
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
        val ctx = appContext ?: return
        runCatching {
            ctx.getSystemService(AudioManager::class.java)
                .abandonAudioFocusRequest(req)
        }
        AppState.addLog("AudioFocus registrazione: abbandonato ($reason)")
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        // La nostra stessa base che parte non deve pausare la
        // registrazione (overdub voluto dall'utente).
        if (PlaybackHub.player.playing &&
                change != AudioManager.AUDIOFOCUS_GAIN) {
            AppState.addLog("AudioFocus registrazione: cambio $change " +
                "ignorato, e' la base AudioLibera in riproduzione")
            return@OnAudioFocusChangeListener
        }
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val transient = change ==
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                resumeOnFocusGain = transient
                AppState.addLog("AudioFocus registrazione: " +
                    if (transient) "interruzione temporanea " +
                        "(chiamata/altra app), pausa con ripresa " +
                        "automatica"
                    else "perso definitivamente, pausa senza " +
                        "ripresa automatica (Riprendi in notifica)")
                if (recorder.recording && !recorder.paused) {
                    autoPausedByFocus = true
                    pauseReason = "interruzione (chiamata/altra app)"
                    // Frame scartati, non silenzio registrato: la
                    // timeline resta pulita e la ripresa e' immediata.
                    recorder.pause(discardOnly = true)
                }
                onStateChanged?.invoke()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                AppState.addLog("AudioFocus registrazione: ducking " +
                    "ignorato (non stiamo riproducendo)")
            AudioManager.AUDIOFOCUS_GAIN -> {
                focusHeld = true
                AppState.addLog("AudioFocus registrazione: riacquistato")
                if (resumeOnFocusGain && recorder.paused &&
                        autoPausedByFocus) {
                    resumeOnFocusGain = false; autoPausedByFocus = false
                    if (recorder.resume()) {
                        pauseReason = ""
                        acquireWakeLock()
                        AppState.addLog("Registrazione: ripresa " +
                            "automatica dopo interruzione")
                    } else {
                        lastError = "Ripresa dopo interruzione " +
                            "fallita: premi Riprendi in notifica"
                    }
                }
                onStateChanged?.invoke()
            }
        }
    }

    // ---- Silencing: il sistema ci sta dando silenzio? ----
    private fun registerRecordingCallback() {
        if (recordingCallback != null) return
        val ctx = appContext ?: return
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(
                    configs: MutableList<AudioRecordingConfiguration>) {
                val mine = configs.firstOrNull {
                    it.clientAudioSessionId == recorder.audioSessionId
                } ?: return // pausa utente: config rimossa, normale
                val silenced = Build.VERSION.SDK_INT >= 29 &&
                    mine.isClientSilenced
                if (silenced == recorder.silenced) return
                recorder.silenced = silenced
                if (silenced && recorder.recording && !recorder.paused) {
                    autoPausedBySilence = true
                    pauseReason = "microfono silenziato dal sistema " +
                        "(altra app/chiamata con precedenza)"
                    AppState.addLog("Registrazione: ATTENZIONE, il " +
                        "sistema sta silenziando il nostro ingresso " +
                        "(isClientSilenced): pausa con frame scartati " +
                        "invece di registrare silenzio")
                    recorder.pause(discardOnly = true)
                } else if (!silenced && autoPausedBySilence &&
                        recorder.paused && !autoPausedByFocus) {
                    autoPausedBySilence = false
                    AppState.addLog("Registrazione: ingresso non piu' " +
                        "silenziato, ripresa automatica")
                    if (recorder.resume()) {
                        pauseReason = ""; acquireWakeLock()
                    } else {
                        lastError = "Ripresa dopo silenziamento " +
                            "fallita: premi Riprendi in notifica"
                    }
                }
                onStateChanged?.invoke()
            }
        }
        runCatching {
            ctx.getSystemService(AudioManager::class.java)
                .registerAudioRecordingCallback(cb, mainHandler)
            recordingCallback = cb
        }.onFailure {
            AppState.addLog("Registrazione: recording callback NON " +
                "registrato: ${it.message} (silencing non rilevabile)")
        }
    }

    private fun unregisterRecordingCallback() {
        val cb = recordingCallback ?: return
        recordingCallback = null
        val ctx = appContext ?: return
        runCatching {
            ctx.getSystemService(AudioManager::class.java)
                .unregisterAudioRecordingCallback(cb)
        }
    }

    // ---- Wake lock: CPU sveglia a schermo spento ----
    private fun acquireWakeLock() {
        val ctx = appContext ?: return
        val wl = wakeLock ?: runCatching {
            ctx.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                    "AudioLibera:registrazione")
                .apply { setReferenceCounted(false) }
        }.onFailure {
            AppState.addLog("Registrazione: wake lock non creabile: " +
                it.message)
        }.getOrNull()?.also { wakeLock = it } ?: return
        if (!wl.isHeld) {
            runCatching { wl.acquire() }
                .onSuccess {
                    AppState.addLog("Registrazione: wake lock CPU " +
                        "acquisito (schermo spento ok)")
                }
                .onFailure {
                    AppState.addLog("Registrazione: wake lock NON " +
                        "acquisito: ${it.message}")
                }
        }
    }

    private fun releaseWakeLock() {
        val wl = wakeLock ?: return
        if (wl.isHeld) runCatching { wl.release() }
    }

    fun fmtDur(sec: Double): String {
        val s = sec.toLong().coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(
            s / 3600, (s % 3600) / 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
    }
}

class RecordingService : Service() {
    companion object {
        const val ACTION_START = "com.davide.audiolibera.REC_START"
        const val ACTION_PAUSE = "com.davide.audiolibera.REC_PAUSE"
        const val ACTION_RESUME = "com.davide.audiolibera.REC_RESUME"
        const val ACTION_STOP = "com.davide.audiolibera.REC_STOP"
        const val ACTION_REFRESH = "com.davide.audiolibera.REC_REFRESH"
        private const val CHANNEL = "registrazione"
        private const val NOTIF_ID = 43
    }

    private val handler = Handler(Looper.getMainLooper())
    private var foregroundStarted = false
    private var shuttingDown = false
    private var tickCount = 0
    private val stateCallback: () -> Unit = { handler.post { refresh() } }

    private val ticker = object : Runnable {
        override fun run() {
            if (shuttingDown) return
            RecordingHub.checkHealth(this@RecordingService)
            if (!RecordingHub.sessionActive) {
                AppState.addLog("RecordingService: nessuna sessione " +
                    "attiva, chiudo servizio (niente zombie)")
                shutdown("sessione finita"); return
            }
            refresh()
            tickCount++
            // Log periodico: prova che in background arrivano frame
            // veri (RMS/picco), con sorgente e ingresso instradato.
            if (tickCount % 5 == 0 && RecordingHub.recorder.recording) {
                val r = RecordingHub.recorder
                AppState.addLog("Registrazione bg: frame=" +
                    "${r.recordedFrames} durata=" +
                    "${RecordingHub.fmtDur(r.recordedDurationSec)} " +
                    "livello=${"%.1f".format(r.levelDb)} dB " +
                    "RMS=${"%.1f".format(r.rmsDb)} dB " +
                    "picco=${"%.1f".format(r.peakDb)} dB " +
                    "paused=${r.paused} silenced=${r.silenced} " +
                    "sorgente=${r.sourceUsed} ingresso=${r.routedDevice}")
            }
            handler.postDelayed(this,
                if (RecordingHub.stopping) 250 else 1_000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,
            "Registrazione AudioLibera",
            NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Registrazione microfono in background: " +
                "tempo, livelli, Pausa/Riprendi/Stop"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        val perm = if (Build.VERSION.SDK_INT >= 33)
            ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        else true
        val micPerm = ContextCompat.checkSelfPermission(this,
            Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        AppState.addLog("RecordingService: creato (Android SDK " +
            "${Build.VERSION.SDK_INT}, targetSdk 35) permessoMic=" +
            "$micPerm permessoNotifiche=" +
            (if (Build.VERSION.SDK_INT >= 33) perm.toString() else "n/a") +
            " notificheAttive=${nm.areNotificationsEnabled()} " +
            "canaleImportance=" +
            "${nm.getNotificationChannel(CHANNEL)?.importance}" +
            if (!perm || !nm.areNotificationsEnabled())
                " — ATTENZIONE: notifica Pausa/Stop puo' non vedersi " +
                "finche' il permesso non e' concesso; indicatore " +
                "microfono di sistema resta visibile"
            else "")
        RecordingHub.onStateChanged = stateCallback
    }

    override fun onStartCommand(intent: Intent?, flags: Int,
                                startId: Int): Int {
        shuttingDown = false
        // PRIMA cosa, sempre (come PlaybackService v1.4.1): chi ci ha
        // avviato con startForegroundService pretende
        // startForeground() entro pochi secondi. Tipo microphone:
        // e' lui che sblocca l'ingresso while-in-use in background
        // e fa comparire l'indicatore microfono di sistema.
        if (!startForegroundWith(buildNotification())) {
            // Senza FGS microphone la registrazione in background
            // sarebbe silenzio: meglio non partire e dirlo.
            RecordingHub.requestStop(this,
                "foreground service microfono non avviabile")
            shutdown("startForeground microphone fallito")
            return START_NOT_STICKY
        }
        val r = RecordingHub.recorder
        AppState.addLog("RecordingService: onStartCommand action=" +
            "${intent?.action ?: "null (riavvio sistema)"} " +
            "recording=${r.recording} paused=${r.paused} " +
            "stopping=${RecordingHub.stopping}")
        when (intent?.action) {
            ACTION_START -> {
                if (!r.recording && !RecordingHub.stopping) {
                    if (!RecordingHub.beginFromService(this)) {
                        shutdown("microfono non avviabile")
                        return START_NOT_STICKY
                    }
                }
            }
            ACTION_PAUSE -> RecordingHub.pause("notifica")
            ACTION_RESUME -> RecordingHub.resume("notifica")
            ACTION_STOP -> RecordingHub.requestStop(this, "notifica")
            ACTION_REFRESH -> AppState.addLog(
                "RecordingService: refresh notifica richiesto")
            else -> if (!RecordingHub.sessionActive) {
                AppState.addLog("RecordingService: avvio senza " +
                    "sessione, chiudo subito (niente zombie)")
                shutdown("nessuna sessione")
                return START_NOT_STICKY
            }
        }
        if (!RecordingHub.sessionActive) {
            shutdown("sessione non attiva dopo comando")
            return START_NOT_STICKY
        }
        handler.removeCallbacks(ticker); handler.post(ticker)
        refresh()
        // NOT_STICKY: config/sessione vivono in RecordingHub; un
        // riavvio vuoto non potrebbe riprendere nulla. Se il
        // processo muore, il recupero avviene dal file su disco.
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swipe dai recenti NON ferma la registrazione
        // (stopWithTask=false): riasserisci la notifica.
        AppState.addLog("RecordingService: task rimossa dai " +
            "recenti, recording=${RecordingHub.recorder.recording} " +
            "paused=${RecordingHub.recorder.paused} — " +
            if (RecordingHub.sessionActive)
                "registrazione e notifica restano"
            else "nessuna sessione, chiudo")
        if (RecordingHub.sessionActive) {
            startForegroundWith(buildNotification())
            refresh()
        } else shutdown("task rimossa senza sessione")
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        AppState.addLog("RecordingService: distrutto")
        handler.removeCallbacks(ticker)
        if (RecordingHub.onStateChanged === stateCallback)
            RecordingHub.onStateChanged = null
        if (RecordingHub.sessionActive && !RecordingHub.stopping) {
            // Distruzione inattesa a registrazione viva: salva il
            // parziale (e il file su disco resta recuperabile).
            AppState.addLog("RecordingService: distrutto con " +
                "sessione attiva, salvo il registrato")
            RecordingHub.requestStop(this, "servizio distrutto")
        }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            getSystemService(NotificationManager::class.java)
                .cancel(NOTIF_ID)
        }
        foregroundStarted = false
        super.onDestroy()
    }

    private fun shutdown(reason: String) {
        if (shuttingDown) return
        shuttingDown = true
        AppState.addLog("RecordingService: shutdown ($reason)")
        handler.removeCallbacks(ticker)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            getSystemService(NotificationManager::class.java)
                .cancel(NOTIF_ID)
        }
        foregroundStarted = false
        stopSelf()
    }

    private fun startForegroundWith(n: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else startForeground(NOTIF_ID, n)
            foregroundStarted = true
            true
        }.onFailure {
            foregroundStarted = false
            AppState.addLog("RecordingService: ERRORE startForeground " +
                "(microphone): ${it.javaClass.simpleName}: " +
                "${it.message} — su Android 14+ servono permesso " +
                "RECORD_AUDIO concesso e FOREGROUND_SERVICE_MICROPHONE " +
                "nel manifest, avviato da app in foreground")
        }.getOrDefault(false)
    }

    private fun actionIntent(action: String, code: Int): PendingIntent =
        PendingIntent.getService(this, code,
            Intent(this, RecordingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun buildNotification(): Notification {
        val r = RecordingHub.recorder
        val open = PendingIntent.getActivity(this, 10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
        val dur = RecordingHub.fmtDur(r.recordedDurationSec)
        val title: String
        val text: String
        when {
            RecordingHub.stopping -> {
                title = "Salvataggio registrazione…"
                text = "$dur registrati, salvo il progetto"
            }
            r.paused -> {
                title = "Registrazione in pausa"
                text = "$dur registrati" +
                    if (RecordingHub.pauseReason.isNotBlank())
                        " · ${RecordingHub.pauseReason}" else ""
            }
            r.recording -> {
                title = "Registrazione in corso"
                text = "$dur · picco ${"%.1f".format(r.peakDb)} dB · " +
                    "RMS ${"%.1f".format(r.rmsDb)} dB"
            }
            else -> {
                title = "Avvio registrazione…"
                text = "Preparo il microfono"
            }
        }
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(if (r.recording)
                "${r.routedDevice} · ${r.formatUsed}" else null)
            .setContentIntent(open)
            // Swipe notifica (Android 14+ lo permette anche per FGS):
            // NON scarta la registrazione, riposta la notifica.
            // Fermare si fa solo con Stop, che salva il progetto.
            .setDeleteIntent(actionIntent(ACTION_REFRESH, 13))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
        if (!RecordingHub.stopping && r.recording) {
            if (r.paused) {
                b.addAction(Notification.Action.Builder(
                    android.R.drawable.ic_media_play, "Riprendi",
                    actionIntent(ACTION_RESUME, 11)).build())
            } else {
                b.addAction(Notification.Action.Builder(
                    android.R.drawable.ic_media_pause, "Pausa",
                    actionIntent(ACTION_PAUSE, 11)).build())
            }
            b.addAction(Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop e salva", actionIntent(ACTION_STOP, 12)).build())
        }
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(
                Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return b.build()
    }

    private fun refresh() {
        if (shuttingDown) return
        if (!RecordingHub.sessionActive) return
        if (foregroundStarted) {
            runCatching {
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIF_ID, buildNotification())
            }.onFailure {
                AppState.addLog("RecordingService: ERRORE " +
                    "aggiornamento notifica: " +
                    "${it.javaClass.simpleName}: ${it.message}")
            }
        } else {
            startForegroundWith(buildNotification())
        }
    }
}
