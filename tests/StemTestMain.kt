import com.davide.audiolibera.*
import com.davide.audiolibera.audio.*
import kotlin.math.*

var failures = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    println((if (cond) "OK  " else "FAIL") + " $name $extra")
    if (!cond) failures++
}
fun tone(sr: Int, sec: Double, freq: Double, amp: Double, ch: Int = 2,
         noiseAmp: Double = 0.0, quietHeadSec: Double = 0.0): PcmAudio {
    val frames = (sr * sec).toInt(); val rnd = kotlin.random.Random(42)
    val data = FloatArray(frames * ch)
    for (f in 0 until frames) {
        val t = f.toDouble() / sr
        val toneAmp = if (t < quietHeadSec) 0.0 else amp
        val v = toneAmp * sin(2 * PI * freq * t) +
            noiseAmp * (rnd.nextDouble() * 2 - 1)
        for (c in 0 until ch) data[f * ch + c] = v.toFloat()
    }
    return PcmAudio("test", sr, ch, data)
}
fun main() {
    // --- Contratto ---
    check("normalize", normalizeStemId(" Voce-Strumenti ") == "voce_strumenti")
    check("normalize vuoto", normalizeStemId("  ") == null && normalizeStemId(null) == null)
    check("label nota", stemLabelFor("batteria", null) == "Batteria")
    check("label fornita vince", stemLabelFor("batteria", "Drums live") == "Drums live")
    check("label ignota", stemLabelFor("sintetizzatore", null) == "Sintetizzatore")
    val meta = SuiteMeta("Teorema", "Marco Ferradini", "Album", "1981", "3", "Pop", "content://x/1")
    val h = stemHandoffFrom("basso", null, "Teorema_2026", "com.davide.vocelibera", meta)!!
    check("handoff", h.stemId == "basso" && h.stemLabel == "Basso" &&
        h.projectToken == "Teorema_2026" && h.returnPackage == "com.davide.vocelibera")
    check("meta summary", meta.summaryLine() == "Marco Ferradini · Album · 1981 · traccia 3 · Pop", meta.summaryLine() ?: "")
    val evil = stemHandoffFrom("voce", null, "p", "com.evil.app", meta)!!
    check("return package dirottato bloccato", evil.returnPackage == "com.davide.vocelibera")
    check("senza stem id null", stemHandoffFrom(null, null, "p", null, meta) == null)
    check("filename", stemReturnFileName(h) == "Teorema_2026_basso.wav", stemReturnFileName(h))
    check("filename token sporco", stemReturnFileName(
        stemHandoffFrom("voce_strumenti", null, "a/b c", null, meta)!!) == "a_b_c_voce_strumenti.wav")
    check("extra names", SuiteContract.EXTRA_STEM_ID == "com.davide.suite.STEM_ID" &&
        SuiteContract.EXTRA_PROJECT_TOKEN == "com.davide.suite.PROJECT_TOKEN" &&
        SuiteContract.EXTRA_RETURN_PACKAGE == "com.davide.suite.RETURN_PACKAGE" &&
        SuiteContract.EXTRA_COVER_URI == "com.davide.suite.COVER_URI")

    // --- Logica preset pura ---
    check("weak peak", isWeakStem(-30.0, -20.0))
    check("weak rms", isWeakStem(-10.0, -50.0))
    check("non weak", !isWeakStem(-6.0, -18.0))
    check("gain gia alto", stemPrudentGainDb(-3.0, false) == 0.0)
    check("gain normale cap 6", abs(stemPrudentGainDb(-20.0, false) - 6.0) < 1e-9)
    check("gain debole cap 3", abs(stemPrudentGainDb(-20.0, true) - 3.0) < 1e-9)
    check("gain verso -3", abs(stemPrudentGainDb(-8.0, false) - 5.0) < 1e-9)
    check("eq voce leggera", stemEqGainsDb("voce").all { abs(it) <= 2.0 })
    check("eq batteria diversa da basso",
        !stemEqGainsDb("batteria").contentEquals(stemEqGainsDb("basso")))

    // --- Preset end-to-end ---
    val sr = 44100
    val normal = tone(sr, 4.0, 220.0, 0.25, noiseAmp = 0.004, quietHeadSec = 1.0)
    val r1 = enhanceStem(normal, "chitarra")
    check("durata/sr/canali invariati", r1.audio.frames == normal.frames &&
        r1.audio.sampleRate == sr && r1.audio.channels == 2)
    check("picco finale <= -1dB", r1.report.peakAfterDb <= -0.99, "${r1.report.peakAfterDb}")
    check("denoise applicato con testa quieta", r1.report.denoiseApplied, r1.report.notes.joinToString(" | "))
    check("note artefatti", r1.report.notes.any { it.contains("artefatti") })

    val drums = tone(sr, 4.0, 90.0, 0.5, noiseAmp = 0.004, quietHeadSec = 1.0)
    val r2 = enhanceStem(drums, "batteria")
    check("batteria niente denoise", !r2.report.denoiseApplied)
    check("batteria durata invariata", r2.audio.frames == drums.frames)

    val weak = tone(sr, 4.0, 440.0, 0.01, noiseAmp = 0.002, quietHeadSec = 1.0)
    val r3 = enhanceStem(weak, "pianoforte")
    check("stem debole riconosciuto", r3.report.weakStem, "peak=${r3.report.peakBeforeDb} rms=${r3.report.rmsBeforeDb}")
    check("stem debole gain <=3", r3.report.gainDb <= 3.0 + 1e-9, "${r3.report.gainDb}")
    check("stem debole niente denoise", !r3.report.denoiseApplied)
    check("stem debole non esploso", r3.report.peakAfterDb < -15.0, "${r3.report.peakAfterDb}")

    val loud = tone(sr, 3.0, 330.0, 0.95)
    // satura di proposito
    for (i in loud.data.indices) loud.data[i] = (loud.data[i] * 1.6f).coerceIn(-1f, 1f)
    val r4 = enhanceStem(loud, "voce")
    check("declip intervenuto", r4.report.declippedSamples > 0, "${r4.report.declippedSamples}")
    check("dopo declip picco <= -1dB", r4.report.peakAfterDb <= -0.99, "${r4.report.peakAfterDb}")
    check("voce durata invariata", r4.audio.frames == loud.frames)

    val silence = PcmAudio("sil", sr, 2, FloatArray(sr * 2 * 2))
    val r5 = enhanceStem(silence, "altro")
    check("silenzio resta silenzio", peakOf(r5.audio) == 0f && r5.audio.frames == silence.frames)

    val short = tone(sr, 0.5, 220.0, 0.3)
    val r6 = enhanceStem(short, "basso")
    check("corto: niente denoise, durata ok", !r6.report.denoiseApplied &&
        r6.audio.frames == short.frames)

    // profilo quieto: musica continua forte -> null
    check("profilo null se niente pausa", quietNoiseProfile(tone(sr, 4.0, 220.0, 0.5)) == null)
    check("profilo ok con pausa rumorosa",
        quietNoiseProfile(tone(sr, 4.0, 220.0, 0.4, noiseAmp = 0.005, quietHeadSec = 1.0)) != null)

    println(if (failures == 0) "TUTTI I TEST OK" else "$failures TEST FALLITI")
    if (failures > 0) kotlin.system.exitProcess(1)
}
