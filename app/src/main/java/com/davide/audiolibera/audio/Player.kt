package com.davide.audiolibera.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tanh

/**
 * Riproduzione PCM float con loop/selezione e SEEK vero (v1.1):
 * toccare la waveform durante la riproduzione sposta subito il punto di
 * ascolto. Protezione picchi: sopra 0.95 soft-clip dolce invece del
 * taglio netto del DAC (il limiter di sicurezza in editor è la difesa
 * principale; questo è solo l'ultimo paracadute).
 */
class PcmPlayer {
    /** true solo quando suona davvero (non in pausa). */
    @Volatile var playing = false; private set
    /** Sessione attiva (in riproduzione o in pausa, anche in background). */
    @Volatile var active = false; private set
    @Volatile var paused = false; private set
    @Volatile var positionFrame = 0; private set
    @Volatile var rangeStartFrame = 0; private set
    @Volatile var rangeEndFrame = 0; private set
    @Volatile var loopEnabled = false; private set
    @Volatile private var volumeFactor = 1f
    private var track: AudioTrack? = null
    private var worker: Thread? = null
    @Volatile private var stopFlag = false
    @Volatile private var seekRequest = -1
    @Volatile private var rangeStart = 0
    @Volatile private var rangeEnd = 0
    @Volatile private var loopRange = false
    @Volatile private var audioRef: PcmAudio? = null
    // v1.4.1: generazione riproduzione. Senza, un worker vecchio
    // sopravvissuto al join(300) di stop() vedeva stopFlag tornato
    // false dal nuovo play() e continuava a suonare il vecchio
    // audio, poi a fine corsa azzerava active/playing della NUOVA
    // riproduzione: servizio chiuso dal ticker, notifica e
    // controlli cuffie spariti con l'audio ancora in corso.
    @Volatile private var generation = 0

    fun play(audio: PcmAudio, startFrame: Int, endFrame: Int, loop: Boolean,
             onEnd: () -> Unit = {}) {
        stop()
        audioRef = audio
        rangeStart = startFrame; rangeEnd = endFrame; loopRange = loop
        rangeStartFrame = startFrame; rangeEndFrame = endFrame
        loopEnabled = loop; paused = false; volumeFactor = 1f
        seekRequest = -1
        val chMask = if (audio.channels == 1) AudioFormat.CHANNEL_OUT_MONO
                     else AudioFormat.CHANNEL_OUT_STEREO
        val minBuf = AudioTrack.getMinBufferSize(audio.sampleRate, chMask,
            AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder()
                .setSampleRate(audio.sampleRate)
                .setChannelMask(chMask)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
            .setBufferSizeInBytes(max(minBuf, 8192 * audio.channels * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t; stopFlag = false; playing = true; active = true
        positionFrame = startFrame
        val gen = ++generation
        t.play()
        worker = thread(name = "audiolibera-player") {
            var pos = startFrame
            val chunk = 2048
            while (!stopFlag && gen == generation) {
                if (paused && seekRequest < 0) {
                    runCatching { t.pause() }
                    while (paused && !stopFlag && gen == generation &&
                            seekRequest < 0)
                        Thread.sleep(50)
                    if (!stopFlag && gen == generation && !paused)
                        runCatching { t.play() }
                    continue
                }
                val seek = seekRequest
                if (seek >= 0) {
                    seekRequest = -1
                    pos = seek.coerceIn(0, audio.frames)
                    if (pos >= rangeEnd) { rangeEnd = audio.frames
                        rangeEndFrame = rangeEnd }
                    runCatching { t.pause(); t.flush()
                        if (!paused) t.play() }
                    if (gen == generation) positionFrame = pos
                }
                if (pos >= rangeEnd) {
                    if (loopRange) pos = rangeStart else break
                }
                val count = minOf(chunk, rangeEnd - pos)
                if (count <= 0) break
                val buf = FloatArray(count * audio.channels)
                System.arraycopy(audio.data, pos * audio.channels, buf, 0, buf.size)
                for (i in buf.indices) {
                    val v = buf[i] * volumeFactor
                    if (v > 0.95f || v < -0.95f)
                        buf[i] = (tanh(v.toDouble() / 0.95) * 0.95).toFloat()
                }
                var written = 0
                while (written < buf.size && !stopFlag &&
                        gen == generation && seekRequest < 0 && !paused) {
                    val w = t.write(buf, written, buf.size - written,
                        AudioTrack.WRITE_NON_BLOCKING)
                    if (w < 0) break
                    if (w == 0) Thread.sleep(10) else written += w
                }
                if (seekRequest < 0 && gen == generation) {
                    pos += if (written >= buf.size) count
                           else written / audio.channels
                    positionFrame = pos
                }
            }
            // Solo la generazione corrente può chiudere lo stato:
            // un worker vecchio non deve spegnere la nuova sessione.
            if (gen == generation) {
                playing = false; active = false; paused = false
            }
            runCatching { t.stop() }; runCatching { t.release() }
            if (!stopFlag && gen == generation) onEnd()
        }
    }

    /** Sposta subito il punto di riproduzione (anche durante il play/pausa). */
    fun seek(frame: Int) {
        if (active) seekRequest = frame
        positionFrame = frame
    }

    fun pause() {
        if (!active || paused) return
        paused = true; playing = false
        runCatching { track?.pause() }
    }

    fun resume() {
        if (!active || !paused) return
        paused = false; playing = true
        runCatching { track?.play() }
    }

    fun setLoop(loop: Boolean) { loopRange = loop; loopEnabled = loop }

    /** Ducking audio focus: 1.0 normale, ~0.2 durante notifiche. */
    fun setVolume(factor: Float) {
        volumeFactor = factor.coerceIn(0f, 1f)
        runCatching { track?.setVolume(volumeFactor) }
    }

    fun stop() {
        generation++
        stopFlag = true; paused = false
        seekRequest = -1
        runCatching { track?.pause(); track?.flush(); track?.stop() }
        worker?.join(300)
        worker = null; track = null; playing = false; active = false
    }
}

/** Dispositivo di ingresso audio reale (microfono telefono/USB/cablato/BT). */
data class InputDevice(
    val id: Int, val name: String, val typeLabel: String,
    val maxChannels: Int, val sampleRates: List<Int>,
    val isBluetooth: Boolean, val isUsb: Boolean,
)

fun listInputDevices(ctx: android.content.Context): List<InputDevice> {
    val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE)
        as android.media.AudioManager
    return am.getDevices(android.media.AudioManager.GET_DEVICES_INPUTS)
        .filter { it.isSource }
        .map { d ->
            val type = when (d.type) {
                android.media.AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Microfono telefono"
                android.media.AudioDeviceInfo.TYPE_USB_DEVICE,
                android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
                android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Cuffie cablate"
                android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth (chiamata)"
                android.media.AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE Audio"
                android.media.AudioDeviceInfo.TYPE_HDMI -> "HDMI"
                else -> "Ingresso tipo ${d.type}"
            }
            InputDevice(
                id = d.id,
                name = d.productName?.toString()?.ifBlank { type } ?: type,
                typeLabel = type,
                maxChannels = d.channelCounts.maxOrNull() ?: 1,
                sampleRates = d.sampleRates.toList(),
                isBluetooth = d.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    d.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
                isUsb = d.type == android.media.AudioDeviceInfo.TYPE_USB_DEVICE ||
                    d.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            )
        }
}

enum class GainMode { MANUALE, AUTOMATICO, CONSIGLIATA }

data class RecorderConfig(
    val sampleRate: Int, val channels: Int, val systemAgc: Boolean,
    val manualGainDb: Double, val deviceId: Int?,
    val gainMode: GainMode, val maxQuality: Boolean,
    val peakProtection: Boolean = true, val peakThresholdDb: Double = -3.0,
    val safetyTrack: Boolean = true,
)

/**
 * Registrazione microfono qualità massima (v1.1):
 * sorgente UNPROCESSED se supportata (niente AGC/NS/AEC di sistema),
 * fallback dichiarato; dispositivo scelto via setPreferredDevice con
 * verifica routedDevice; float32 o PCM16 secondo supporto reale;
 * meter professionale (picco, RMS, peak-hold, clip latch);
 * guadagno manuale/automatico dolce/ibrido consigliato.
 * Il guadagno è digitale post-ADC: non recupera saturazione d'ingresso.
 */
class MicRecorder {
    @Volatile var recording = false; private set
    @Volatile var monitoring = false; private set
    /** Pausa: utente (AudioRecord fermo, indicatore sistema spento)
     *  oppure interruzione (AudioRecord aperto ma frame scartati,
     *  cosi' focus/silencing possono far riprendere senza buchi
     *  di silenzio nella timeline). recording resta true. */
    @Volatile var paused = false; private set
    @Volatile var pauseDiscarding = false; private set
    @Volatile var recordedFrames = 0L; private set
    @Volatile var audioSessionId = 0; private set
    /** true se il sistema silenzia il nostro ingresso (altra app/
     *  chiamata con precedenza, o background senza FGS microfono). */
    @Volatile var silenced = false
    @Volatile var fatalError: String? = null; private set
    /** Eventi per il log tecnico (routing, errori lettura, pausa). */
    @Volatile var onEvent: ((String) -> Unit)? = null
    /**
     * Cartella sink su disco per la registrazione vera (impostata da
     * RecordingHub): i chunk vanno in audio.f32/safety.f32 invece
     * che in RAM. Una registrazione lunga in background non deve
     * morire di OOM (float32 stereo 96k = ~46 MB/min, x2 con la
     * traccia di sicurezza) e se il processo viene ucciso il file
     * resta recuperabile (meta.txt + state.txt). null = solo RAM
     * (prova livello / uso legacy).
     */
    @Volatile var sinkDir: File? = null
    val recordedDurationSec: Double
        get() = if (actualSampleRate > 0)
            recordedFrames.toDouble() / actualSampleRate else 0.0
    @Volatile var levelDb = -120.0; private set
    @Volatile var rmsDb = -120.0; private set
    @Volatile var peakDb = -120.0; private set
    @Volatile var peakHoldDb = -120.0; private set
    @Volatile var clippedSamples = 0; private set
    @Volatile var clipEvents = 0; private set
    @Volatile var clipLatch = false; private set
    @Volatile var currentGainDb = 0.0; private set
    @Volatile var sourceUsed = ""; private set
    @Volatile var formatUsed = ""; private set
    @Volatile var routedDevice = ""; private set
    @Volatile var actualSampleRate = 48000; private set
    @Volatile var actualChannels = 1; private set
    private var record: AudioRecord? = null
    private var agc: AutomaticGainControl? = null
    private var worker: Thread? = null
    @Volatile private var stopFlag = false
    private val chunks = ArrayList<FloatArray>()
    private val safetyChunks = ArrayList<FloatArray>()
    @Volatile var gainReductionDb = 0.0; private set
    @Volatile var trendWarning = false; private set
    @Volatile var hasSafetyTrack = false; private set
    private val autoGain = AutoGain()
    // Generazione worker (come PcmPlayer v1.4.1): un worker vecchio
    // sopravvissuto al join non deve appendere alla nuova sessione.
    @Volatile private var generation = 0
    private var sinkOut: BufferedOutputStream? = null
    @Volatile private var sinkActive = false
    private var safetyOut: BufferedOutputStream? = null
    @Volatile private var harvested = true
    @Volatile var manualGainDb = 0.0
    @Volatile private var gainMode = GainMode.MANUALE
    @Volatile private var lockedGainDb = 0.0

    fun resetClip() { clipLatch = false; clipEvents = 0; clippedSamples = 0 }

    private fun negotiate(ctx: android.content.Context, cfg: RecorderConfig,
                          device: android.media.AudioDeviceInfo?): Pair<Int, Int> {
        var sr = cfg.sampleRate
        var ch = cfg.channels
        if (cfg.maxQuality) {
            val rates = device?.sampleRates?.toList().orEmpty()
            sr = when {
                rates.any { it >= 96000 } -> 96000
                rates.any { it == 48000 } || rates.isEmpty() -> 48000
                else -> rates.max()
            }
            val maxCh = device?.channelCounts?.maxOrNull() ?: 1
            ch = minOf(cfg.channels, maxOf(1, maxCh))
        }
        return sr to ch
    }

    fun start(ctx: android.content.Context, cfg: RecorderConfig,
              monitorOnly: Boolean): Boolean {
        stopInternal()
        val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE)
            as android.media.AudioManager
        val device = cfg.deviceId?.let { id ->
            am.getDevices(android.media.AudioManager.GET_DEVICES_INPUTS)
                .firstOrNull { it.id == id }
        }
        val (sr, ch) = negotiate(ctx, cfg, device)
        val chMask = if (ch == 1) AudioFormat.CHANNEL_IN_MONO
                     else AudioFormat.CHANNEL_IN_STEREO
        val unprocessedOk = am.getProperty(
            android.media.AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val sources = if (unprocessedOk)
            listOf(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED (grezzo, niente AGC/NS/AEC sistema)",
                   MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION (fallback)",
                   MediaRecorder.AudioSource.MIC to "MIC (fallback)")
        else listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
                    MediaRecorder.AudioSource.MIC to "MIC (fallback)")
        var rec: AudioRecord? = null
        var floatIn = true
        for ((source, label) in sources) {
            for (enc in intArrayOf(AudioFormat.ENCODING_PCM_FLOAT,
                                    AudioFormat.ENCODING_PCM_16BIT)) {
                val minBuf = AudioRecord.getMinBufferSize(sr, chMask, enc)
                if (minBuf <= 0) continue
                val r = try {
                    AudioRecord(source, sr, chMask, enc,
                        max(minBuf, 8192 * ch * 4))
                } catch (e: SecurityException) { return false }
                  catch (e: Exception) { null }
                if (r != null && r.state == AudioRecord.STATE_INITIALIZED) {
                    rec = r; floatIn = enc == AudioFormat.ENCODING_PCM_FLOAT
                    sourceUsed = label
                    break
                }
                r?.release()
            }
            if (rec != null) break
        }
        val r = rec ?: return false
        if (device != null) r.setPreferredDevice(device)
        if (cfg.systemAgc && sourceUsed.startsWith("MIC") &&
            AutomaticGainControl.isAvailable()) {
            agc = AutomaticGainControl.create(r.audioSessionId)?.apply { enabled = true }
        }
        actualSampleRate = sr; actualChannels = ch
        formatUsed = "$sr Hz · ${if (ch == 1) "mono" else "stereo"} · " +
            if (floatIn) "float32" else "PCM16"
        gainMode = cfg.gainMode
        manualGainDb = cfg.manualGainDb
        if (!monitorOnly && cfg.gainMode == GainMode.CONSIGLIATA) {
            // ibrida: guadagno trovato in prova livello, bloccato in registrazione
            lockedGainDb = currentGainDb
        } else if (monitorOnly || cfg.gainMode == GainMode.AUTOMATICO) {
            autoGain.reset(cfg.manualGainDb)
        }
        record = r; chunks.clear(); safetyChunks.clear()
        hasSafetyTrack = false; gainReductionDb = 0.0; trendWarning = false
        paused = false; pauseDiscarding = false; silenced = false
        fatalError = null; audioSessionId = r.audioSessionId
        if (!monitorOnly) {
            recordedFrames = 0L; harvested = false
            // Sink su disco: aperto/troncato solo ORA che AudioRecord
            // esiste davvero, cosi' un avvio fallito non distrugge la
            // registrazione precedente ancora recuperabile.
            val dir = sinkDir
            if (dir != null) {
                runCatching {
                    dir.mkdirs()
                    File(dir, "meta.txt").writeText(
                        "Registrazione\n$sr\n$ch\n$sourceUsed\n")
                    File(dir, "state.txt").writeText("recording")
                    sinkOut = BufferedOutputStream(
                        FileOutputStream(File(dir, "audio.f32")), 64 * 1024)
                    if (cfg.safetyTrack) {
                        safetyOut = BufferedOutputStream(FileOutputStream(
                            File(dir, "safety.f32")), 64 * 1024)
                    } else {
                        // Niente traccia sicurezza vecchia spacciata
                        // per quella di questa registrazione.
                        safetyOut = null
                        File(dir, "safety.f32").delete()
                    }
                    sinkActive = true
                }.onFailure {
                    onEvent?.invoke("Registrazione: sink su disco NON " +
                        "apribile (${it.message}), continuo in RAM")
                    runCatching { sinkOut?.close() }
                    runCatching { safetyOut?.close() }
                    sinkOut = null; safetyOut = null; sinkActive = false
                }
            }
        }
        val protector = if (cfg.peakProtection && !monitorOnly)
            PeakProtector(sr, ch, cfg.peakThresholdDb, true) else null
        if (!monitorOnly) { resetClip(); peakDb = -120.0; peakHoldDb = -120.0 }
        stopFlag = false
        recording = !monitorOnly; monitoring = monitorOnly
        val started = runCatching {
            r.startRecording()
            r.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }.getOrDefault(false)
        if (!started) {
            // Microfono sottratto/non avviabile: fallisci pulito,
            // niente crash del servizio ne' sessione fantasma.
            onEvent?.invoke("Registrazione: AudioRecord non parte " +
                "(recordingState=${r.recordingState}, sorgente " +
                "$sourceUsed)")
            recording = false; monitoring = false
            runCatching { sinkOut?.close() }; sinkOut = null
            runCatching { safetyOut?.close() }; safetyOut = null
            sinkDir?.let { dir ->
                runCatching { File(dir, "state.txt").writeText("stopped") }
            }
            runCatching { r.release() }; record = null
            return false
        }
        routedDevice = r.routedDevice?.let {
            "${it.productName} (tipo ${it.type})" } ?: "sistema"
        r.addOnRoutingChangedListener({ ar ->
            val now = ar.routedDevice?.let {
                "${it.productName} (tipo ${it.type})" } ?: "sistema"
            if (now != routedDevice) {
                routedDevice = now
                onEvent?.invoke("Registrazione: ingresso instradato " +
                    "cambiato -> $now (sorgente $sourceUsed)")
            }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
        val gen = ++generation
        worker = thread(name = "audiolibera-rec") {
            val fbuf = FloatArray(4096 * ch)
            val sbuf = ShortArray(4096 * ch)
            // Buffer riusato per la scrittura float32 LE su disco.
            val byteBuf = ByteBuffer.allocate(4096 * ch * 4)
                .order(ByteOrder.LITTLE_ENDIAN)
            fun writeSink(out: BufferedOutputStream, data: FloatArray,
                          count: Int) {
                byteBuf.clear()
                byteBuf.asFloatBuffer().put(data, 0, count)
                out.write(byteBuf.array(), 0, count * 4)
            }
            var lastTime = System.nanoTime()
            var lastFlush = System.currentTimeMillis()
            var wasClipping = false
            var consecutiveErrors = 0
            while (!stopFlag && gen == generation) {
                if (paused && !pauseDiscarding) {
                    // Pausa utente: AudioRecord fermo, niente lettura.
                    lastTime = System.nanoTime()
                    Thread.sleep(50); continue
                }
                val read: Int
                val raw: FloatArray
                if (floatIn) {
                    read = r.read(fbuf, 0, fbuf.size, AudioRecord.READ_BLOCKING)
                    raw = fbuf
                } else {
                    read = r.read(sbuf, 0, sbuf.size, AudioRecord.READ_BLOCKING)
                    raw = FloatArray(max(0, read)) { sbuf[it] / 32768f }
                }
                if (stopFlag || gen != generation) break
                if (read <= 0) {
                    if (paused) continue // stop() della pausa utente
                    consecutiveErrors++
                    // ERROR_DEAD_OBJECT (-6): ingresso morto (device
                    // rimosso/mic sottratto). Altri errori ripetuti:
                    // non girare a vuoto in silenzio per sempre.
                    if (read == AudioRecord.ERROR_DEAD_OBJECT ||
                            consecutiveErrors > 100) {
                        fatalError = "lettura microfono fallita " +
                            "(codice $read, errori consecutivi " +
                            "$consecutiveErrors)"
                        onEvent?.invoke("Registrazione: ERRORE FATALE " +
                            "$fatalError a frame $recordedFrames, " +
                            "sorgente $sourceUsed, ingresso $routedDevice")
                        break
                    }
                    Thread.sleep(20); continue
                }
                consecutiveErrors = 0
                if (paused) {
                    // Interruzione: frame letti e SCARTATI, la timeline
                    // non si riempie di silenzio; oppure chunk a cavallo
                    // della pausa utente (<85 ms persi, dichiarato).
                    levelDb = -120.0; rmsDb = -120.0
                    lastTime = System.nanoTime()
                    continue
                }
                val now = System.nanoTime()
                // dt clampato: dopo pausa/stallo background un dt enorme
                // farebbe saltare auto-gain e peak-hold.
                val dt = minOf(0.5, (now - lastTime) / 1e9); lastTime = now
                // guadagno applicato (digitale, post-ADC)
                val gainDbNow = when {
                    gainMode == GainMode.MANUALE -> manualGainDb
                    gainMode == GainMode.CONSIGLIATA && !monitorOnly -> lockedGainDb
                    else -> autoGain.gainDb
                }
                currentGainDb = gainDbNow
                val g = dbToLin(gainDbNow).toFloat()
                var copy = FloatArray(read)
                for (i in 0 until read) copy[i] = raw[i] * g
                if (!monitorOnly && cfg.safetyTrack) {
                    val safety = FloatArray(read) { copy[it] * 0.2512f } // -12 dB
                    val so = safetyOut
                    if (so != null) {
                        try { writeSink(so, safety, read) }
                        catch (e: IOException) {
                            fatalError = "scrittura traccia sicurezza " +
                                "fallita: ${e.message}"
                            onEvent?.invoke("Registrazione: ERRORE " +
                                "FATALE $fatalError")
                            break
                        }
                    } else synchronized(safetyChunks) { safetyChunks.add(safety) }
                    hasSafetyTrack = true
                }
                if (protector != null) {
                    copy = protector.process(copy, read)
                    gainReductionDb = protector.gainReductionDb
                    trendWarning = protector.trendWarning
                }
                val stats = meterStats(copy, read)
                levelDb = stats.peakDb; rmsDb = stats.rmsDb
                if (stats.peakDb > peakDb) peakDb = stats.peakDb
                peakHoldDb = max(stats.peakDb, peakHoldDb - 12.0 * dt)
                if (stats.clipSamples > 0) {
                    clippedSamples += stats.clipSamples
                    if (!wasClipping) clipEvents++
                    clipLatch = true; wasClipping = true
                } else wasClipping = false
                if (gainMode != GainMode.MANUALE &&
                    (monitorOnly || gainMode == GainMode.AUTOMATICO)) {
                    autoGain.update(stats.peakDb, dt, stats.clipSamples > 0)
                }
                if (!monitorOnly) {
                    val so = sinkOut
                    if (so != null) {
                        try { writeSink(so, copy, read) }
                        catch (e: IOException) {
                            fatalError = "scrittura su disco fallita " +
                                "(spazio?): ${e.message}"
                            onEvent?.invoke("Registrazione: ERRORE " +
                                "FATALE $fatalError a frame " +
                                "$recordedFrames")
                            break
                        }
                        // Flush periodico: kill del processo = persi
                        // al massimo ~5 s, il resto e' recuperabile.
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastFlush > 5_000) {
                            lastFlush = nowMs
                            runCatching { so.flush(); safetyOut?.flush() }
                        }
                    } else synchronized(chunks) { chunks.add(copy) }
                    recordedFrames += read / ch
                }
            }
            if (gen == generation && fatalError != null) {
                // Il servizio se ne accorge dal ticker e salva il
                // parziale: niente registrazione zombie silenziosa.
                recording = false; monitoring = false; paused = false
            }
        }
        return true
    }

    private fun stopInternal() {
        val wasRecording = recording
        generation++
        stopFlag = true; paused = false; pauseDiscarding = false
        runCatching { record?.stop() }
        worker?.join(1500)
        if (worker?.isAlive == true)
            onEvent?.invoke("Registrazione: worker lettura non chiuso " +
                "in 1,5 s, generazione invalidata (non appende piu')")
        worker = null
        runCatching { agc?.release() }; agc = null
        runCatching { record?.release() }; record = null
        runCatching { sinkOut?.flush(); sinkOut?.close() }; sinkOut = null
        runCatching { safetyOut?.flush(); safetyOut?.close() }
        safetyOut = null
        // Anche dopo errore fatale (recording gia' false): altrimenti
        // il recupero orfano ricaricherebbe la stessa registrazione.
        if (wasRecording || fatalError != null) sinkDir?.let { dir ->
            runCatching { File(dir, "state.txt").writeText("stopped") }
        }
        recording = false; monitoring = false
        levelDb = -120.0; rmsDb = -120.0
    }

    /**
     * Pausa senza chiudere la sessione. [discardOnly]=false (utente):
     * AudioRecord.stop(), microfono davvero fermo e indicatore di
     * sistema spento. true (interruzione focus/silencing): si continua
     * a leggere scartando, cosi' la ripresa e' immediata e senza
     * silenzio registrato.
     */
    fun pause(discardOnly: Boolean): Boolean {
        if (!recording || paused) return false
        paused = true; pauseDiscarding = discardOnly
        if (!discardOnly) runCatching { record?.stop() }
        levelDb = -120.0; rmsDb = -120.0
        onEvent?.invoke("Registrazione: pausa a frame $recordedFrames " +
            "(${recordedDurationSec}s registrati, " +
            if (discardOnly) "microfono aperto ma frame scartati)"
            else "microfono fermo)")
        return true
    }

    fun resume(): Boolean {
        if (!recording || !paused) return false
        if (!pauseDiscarding) {
            val ok = runCatching {
                record?.startRecording()
                record?.recordingState ==
                    AudioRecord.RECORDSTATE_RECORDING
            }.getOrDefault(false)
            if (!ok) {
                onEvent?.invoke("Registrazione: ripresa FALLITA, " +
                    "AudioRecord non riparte (ingresso $routedDevice, " +
                    "sorgente $sourceUsed), resto in pausa")
                return false
            }
        }
        paused = false; pauseDiscarding = false
        onEvent?.invoke("Registrazione: ripresa da frame $recordedFrames")
        return true
    }

    private fun readSink(file: File): FloatArray? {
        if (!file.exists() || file.length() < 4) return null
        val bytes = file.readBytes()
        val usable = bytes.size - (bytes.size % 4)
        val fb = ByteBuffer.wrap(bytes, 0, usable)
            .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }

    fun stopMonitor() { if (monitoring) stopInternal() }

    /** Traccia di sicurezza a -12 dB dello stesso ingresso. */
    fun safetyAudio(name: String): PcmAudio? {
        if (!hasSafetyTrack) return null
        runCatching { safetyOut?.flush() }
        if (sinkActive) sinkDir?.let { dir ->
            readSink(File(dir, "safety.f32"))?.let { data ->
                val frames = data.size / actualChannels
                if (frames > 0) return PcmAudio(name, actualSampleRate,
                    actualChannels, data.copyOf(frames * actualChannels))
            }
        }
        val total = synchronized(safetyChunks) { safetyChunks.sumOf { it.size } }
        if (total == 0) return null
        val data = FloatArray(total)
        var pos = 0
        synchronized(safetyChunks) {
            for (c in safetyChunks) { c.copyInto(data, pos); pos += c.size }
        }
        val frames = data.size / actualChannels
        return PcmAudio(name, actualSampleRate, actualChannels,
            data.copyOf(frames * actualChannels))
    }

    fun stop(name: String): PcmAudio? {
        if (harvested && !recording) return null
        harvested = true
        stopInternal()
        if (sinkActive) sinkDir?.let { dir ->
            readSink(File(dir, "audio.f32"))?.let { data ->
                val frames = data.size / actualChannels
                if (frames > 0) return PcmAudio(name, actualSampleRate,
                    actualChannels, data.copyOf(frames * actualChannels))
            }
        }
        val total = synchronized(chunks) { chunks.sumOf { it.size } }
        if (total == 0) return null
        val data = FloatArray(total)
        var pos = 0
        synchronized(chunks) { for (c in chunks) { c.copyInto(data, pos); pos += c.size } }
        val frames = data.size / actualChannels
        return PcmAudio(name, actualSampleRate, actualChannels,
            data.copyOf(frames * actualChannels))
    }
}
