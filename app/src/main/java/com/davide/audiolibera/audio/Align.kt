package com.davide.audiolibera.audio

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * "Allinea base e voce" (v1.2): analisi DSP locale originale, nessun
 * database internet, nessun cloud, nessuna IA generativa finta.
 *
 * Convenzione offset: tempoBase = tempoVoce + offsetSec.
 * Esempio Teorema: la voce entra a ~6,5 s nella registrazione e a
 * ~15,2 s nella base karaoke -> offsetSec ~ +8,7 s. Nel mix l'intro
 * della base (0..8,7 s) suona prima dell'inizio del file voce.
 */

data class AlignCandidate(
    val offsetSec: Double,
    val confidence: Int,          // 0..100, stima onesta dal punteggio
    val method: String,
    val explanation: String,
)

data class AlignAnalysis(
    val voiceStartSec: Double,    // inizio canto rilevato nella voce
    val baseStartSec: Double,     // inizio audio rilevato nella base
    val voiceBpm: Double,
    val baseBpm: Double,
    val suggestedStretchPercent: Double, // + = base rallentata (più lunga)
    val candidates: List<AlignCandidate>,
    val baseSectionsSec: List<Double>,   // marcatori sezione sulla base
    val voiceSectionsSec: List<Double>,
    val residualScore: Double,    // 0..1: quanto residuo base c'è nella voce
    val advice: List<String>,
)

// ---------- Envelope / onset ----------

private class Envelope(val hopSec: Double, val energy: FloatArray,
                       val onset: FloatArray)

private fun envelope(a: PcmAudio, hopSec: Double = 0.01): Envelope {
    val mono = a.monoMix()
    val hop = max(1, (hopSec * a.sampleRate).roundToInt())
    val n = max(1, mono.size / hop)
    val energy = FloatArray(n)
    for (i in 0 until n) {
        var s = 0.0
        val start = i * hop
        val end = min(mono.size, start + hop)
        var j = start
        while (j < end) { s += mono[j].toDouble() * mono[j]; j++ }
        energy[i] = sqrt(s / max(1, end - start)).toFloat()
    }
    // Onset = flusso spettrale (somma delle salite di magnitudine FFT):
    // molto più affidabile della sola energia per beat/attacchi
    // (validato: base sintetica 120 BPM stimata 113 con energia, 120 con flux).
    val fftSize = when {
        a.sampleRate >= 32000 -> 2048
        a.sampleRate >= 16000 -> 1024
        else -> 512
    }
    val onset = FloatArray(n)
    val window = DoubleArray(fftSize) { i ->
        0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * i / (fftSize - 1)) }
    var prevMag: DoubleArray? = null
    for (i in 0 until n) {
        val start = i * hop
        val re = DoubleArray(fftSize); val im = DoubleArray(fftSize)
        val avail = min(fftSize, mono.size - start)
        for (j in 0 until avail) re[j] = mono[start + j] * window[j]
        fft(re, im, false)
        val mag = DoubleArray(fftSize / 2) { k ->
            sqrt(re[k] * re[k] + im[k] * im[k]) }
        val prev = prevMag
        if (prev != null) {
            var flux = 0.0
            for (k in mag.indices) {
                val d = mag[k] - prev[k]
                if (d > 0) flux += d
            }
            onset[i] = flux.toFloat()
        }
        prevMag = mag
    }
    val smooth = FloatArray(n)
    for (i in 0 until n) {
        var s = 0f; var c = 0
        for (k in -1..1) {
            val idx = i + k
            if (idx in 0 until n) { s += onset[idx]; c++ }
        }
        smooth[i] = s / c
    }
    return Envelope(hopSec, energy, smooth)
}

/** Primo istante con energia sostenuta sopra soglia (inizio canto/audio). */
private fun firstSustained(env: Envelope): Double {
    val peak = env.energy.maxOrNull() ?: 0f
    if (peak <= 0f) return 0.0
    val sorted = env.energy.sortedArray()
    val floor = sorted[(sorted.size * 0.2).toInt().coerceIn(0, sorted.size - 1)]
    val thr = max(floor * 6f, peak * 0.05f)
    val sustain = max(1, (0.30 / env.hopSec).roundToInt())
    var run = 0
    for (i in env.energy.indices) {
        if (env.energy[i] > thr) {
            run++
            if (run >= sustain) return max(0.0, (i - sustain + 1) * env.hopSec)
        } else run = 0
    }
    return 0.0
}

/** Stima BPM da autocorrelazione dell'onset envelope (40..180 BPM). */
private fun estimateBpm(env: Envelope): Double {
    val x = env.onset
    if (x.size < 200) return 0.0
    val mean = x.average().toFloat()
    val minLag = (60.0 / 180.0 / env.hopSec).roundToInt()
    val maxLag = min(x.size / 2, (60.0 / 40.0 / env.hopSec).roundToInt())
    var bestLag = 0; var best = -1.0
    val scores = HashMap<Int, Double>()
    for (lag in minLag..maxLag) {
        var s = 0.0; var e1 = 0.0; var e2 = 0.0
        var i = 0
        while (i + lag < x.size) {
            val a = (x[i] - mean).toDouble(); val b = (x[i + lag] - mean).toDouble()
            s += a * b; e1 += a * a; e2 += b * b
            i += 2 // passo 20 ms: abbastanza per la stima, 4x più veloce
        }
        val score = if (e1 > 0 && e2 > 0) s / sqrt(e1 * e2) else 0.0
        // Preferenza dolce per 60..140 BPM (evita ottave estreme).
        val bpm = 60.0 / (lag * env.hopSec)
        val weight = (if (bpm in 55.0..145.0) 1.0 else 0.82) *
            (if (bpm >= 90.0) 1.08 else 1.0) // evita mezza velocità
        scores[lag] = score * weight
        if (score * weight > best) { best = score * weight; bestLag = lag }
    }
    if (bestLag <= 0) return 0.0
    // Interpolazione parabolica: il lag è quantizzato a 10 ms.
    val y0 = scores[bestLag - 1] ?: best
    val y1 = best
    val y2 = scores[bestLag + 1] ?: best
    val denom = y0 - 2 * y1 + y2
    val shift = if (denom != 0.0) (0.5 * (y0 - y2) / denom).coerceIn(-1.0, 1.0)
                else 0.0
    return 60.0 / ((bestLag + shift) * env.hopSec)
}

/** Marcatori di sezione: picchi di novità energetica distanti >= 8 s. */
private fun sections(env: Envelope): List<Double> {
    val win = (2.0 / env.hopSec).roundToInt()
    val novelty = FloatArray(env.energy.size)
    for (i in env.energy.indices) {
        var before = 0.0; var after = 0.0; var cb = 0; var ca = 0
        for (k in 1..win) {
            if (i - k >= 0) { before += env.energy[i - k]; cb++ }
            if (i + k < env.energy.size) { after += env.energy[i + k]; ca++ }
        }
        novelty[i] = if (cb > 0 && ca > 0)
            abs(after / ca - before / cb).toFloat() else 0f
    }
    val peak = novelty.maxOrNull() ?: 0f
    if (peak <= 0f) return emptyList()
    val out = ArrayList<Double>()
    var last = -100.0
    val order = novelty.indices.sortedByDescending { novelty[it] }
    for (i in order) {
        if (novelty[i] < peak * 0.22f) break
        val t = i * env.hopSec
        if (t < 4.0 || t > env.energy.size * env.hopSec - 4.0) continue
        if (out.all { abs(it - t) >= 8.0 }) out.add(t)
        if (out.size >= 8) break
    }
    return out.sorted()
}

// ---------- Cross-correlazione via FFT ----------

/**
 * Correlazione normalizzata approx: per ogni lag L (campioni dell'array),
 * punteggio tra a[i] e b[i+L]. Ritorna array indicizzato da lag+offset0.
 */
private fun xcorr(a: FloatArray, b: FloatArray): Pair<FloatArray, Int> {
    var n = 1
    while (n < a.size + b.size) n *= 2
    val ar = DoubleArray(n); val ai = DoubleArray(n)
    val br = DoubleArray(n); val bi = DoubleArray(n)
    // a invertita: convoluzione = correlazione
    for (i in a.indices) ar[i] = a[a.size - 1 - i].toDouble()
    for (i in b.indices) br[i] = b[i].toDouble()
    fft(ar, ai, false); fft(br, bi, false)
    for (i in 0 until n) {
        val r = ar[i] * br[i] - ai[i] * bi[i]
        val im = ar[i] * bi[i] + ai[i] * br[i]
        ar[i] = r; ai[i] = im
    }
    fft(ar, ai, true)
    // conv[k] = sum a[i] * b[i + (k - (a.size-1))]
    val lag0 = a.size - 1
    val ea = sqrt(a.sumOf { it.toDouble() * it }.coerceAtLeast(1e-12))
    val eb = sqrt(b.sumOf { it.toDouble() * it }.coerceAtLeast(1e-12))
    val out = FloatArray(a.size + b.size - 1)
    for (k in out.indices) out[k] = (ar[k] / (ea * eb)).toFloat()
    return out to lag0
}

private fun topPeaks(scores: FloatArray, lag0: Int, hopSec: Double,
                     count: Int, minSepSec: Double): List<Pair<Double, Float>> {
    val order = scores.indices.sortedByDescending { scores[it] }
    val picked = ArrayList<Pair<Double, Float>>()
    for (idx in order) {
        val lagSec = (idx - lag0) * hopSec
        if (picked.all { abs(it.first - lagSec) >= minSepSec })
            picked.add(lagSec to scores[idx])
        if (picked.size >= count) break
    }
    return picked
}

/** Mono decimato a ~rateHz con media mobile (anti-alias grezzo ma onesto). */
private fun decimatedMono(a: PcmAudio, rateHz: Int): FloatArray {
    val mono = a.monoMix()
    val step = max(1, a.sampleRate / rateHz)
    val n = mono.size / step
    val out = FloatArray(n)
    for (i in 0 until n) {
        var s = 0f
        val start = i * step
        for (j in start until min(mono.size, start + step)) s += mono[j]
        out[i] = s / step
    }
    // Rimozione DC / passa-alto grezzo: aiuta il residuo base.
    var lp = 0f
    for (i in out.indices) {
        lp += 0.02f * (out[i] - lp)
        out[i] -= lp
    }
    return out
}

// ---------- DTW su onset envelope ----------

private fun dtwOffset(voice: Envelope, base: Envelope): Pair<Double, Double>? {
    // Riduzione a hop 0,1 s.
    fun down(env: Envelope): FloatArray {
        val f = max(1, (0.1 / env.hopSec).roundToInt())
        val n = env.onset.size / f
        val out = FloatArray(n)
        for (i in 0 until n) {
            var s = 0f
            for (k in 0 until f) s += env.onset[i * f + k]
            out[i] = s / f
        }
        val peak = out.maxOrNull() ?: 1f
        if (peak > 0) for (i in out.indices) out[i] /= peak
        return out
    }
    val v = down(voice); val b = down(base)
    if (v.size < 20 || b.size < 20) return null
    val band = max(50, (max(v.size, b.size) * 0.35).roundToInt())
    val inf = 1e18
    var prev = DoubleArray(b.size) { inf }
    var cur = DoubleArray(b.size) { inf }
    // Backpointer compatto: scelta 0=diag 1=su 2=sinistra, solo banda.
    val choice = Array(v.size) { ByteArray(b.size) }
    for (i in v.indices) {
        val jFrom = max(0, i - band); val jTo = min(b.size - 1, i + band)
        for (j in jFrom..jTo) {
            val cost = abs(v[i] - b[j]).toDouble()
            if (i == 0 && j == 0) { cur[j] = cost; continue }
            var best = inf; var ch: Byte = 0
            if (i > 0 && j > 0 && prev[j - 1] < best) { best = prev[j - 1]; ch = 0 }
            if (i > 0 && prev[j] < best) { best = prev[j]; ch = 1 }
            if (j > 0 && cur[j - 1] < best) { best = cur[j - 1]; ch = 2 }
            cur[j] = cost + if (best >= inf) 1e6 else best
            choice[i][j] = ch
        }
        val tmp = prev; prev = cur; cur = tmp
        cur.fill(inf)
    }
    // Fine: miglior j sull'ultima riga entro banda.
    var jEnd = -1; var bestEnd = inf
    for (j in b.indices) if (prev[j] < bestEnd) { bestEnd = prev[j]; jEnd = j }
    if (jEnd < 0) return null
    // Backtrack raccogliendo offset dove l'onset voce è significativo.
    val offsets = ArrayList<Double>()
    var i = v.size - 1; var j = jEnd
    var guard = 0
    while (i > 0 && j > 0 && guard++ < v.size + b.size) {
        if (v[i] > 0.25f) offsets.add((j - i) * 0.1)
        when (choice[i][j].toInt()) {
            0 -> { i--; j-- }
            1 -> i--
            else -> j--
        }
    }
    if (offsets.size < 10) return null
    offsets.sort()
    val median = offsets[offsets.size / 2]
    val spread = offsets[(offsets.size * 0.75).toInt()] -
        offsets[(offsets.size * 0.25).toInt()]
    val quality = (1.0 - min(1.0, spread / 4.0)).coerceIn(0.0, 1.0)
    return median to quality
}

// ---------- Analisi completa ----------

fun analyzeAlignment(voice: PcmAudio, base: PcmAudio): AlignAnalysis {
    val vEnv = envelope(voice)
    val bEnv = envelope(base)
    val voiceStart = firstSustained(vEnv)
    val baseStart = firstSustained(bEnv)
    val voiceBpm = estimateBpm(vEnv)
    val baseBpm = estimateBpm(bEnv)
    val stretch = if (voiceBpm > 0 && baseBpm > 0) {
        // Base più veloce (BPM alto) va rallentata: durata * baseBpm/voiceBpm.
        var ratio = baseBpm / voiceBpm
        // Correggi ottave: 130 vs 65 è lo stesso tempo.
        while (ratio > 1.45) ratio /= 2
        while (ratio < 0.69) ratio *= 2
        ((ratio - 1.0) * 100).coerceIn(-12.0, 12.0)
    } else 0.0

    val candidates = ArrayList<AlignCandidate>()

    // 1) Cross-correlazione waveform decimata: trova il residuo della
    //    vecchia base dentro la registrazione voce (caso Teorema).
    val vWave = decimatedMono(voice, 2000)
    val bWave = decimatedMono(base, 2000)
    val (waveScores, waveLag0) = xcorr(vWave, bWave)
    val wavePeaks = topPeaks(waveScores, waveLag0, 1.0 / 2000.0, 4, 1.5)
    val residual = (wavePeaks.firstOrNull()?.second ?: 0f).toDouble()
        .coerceIn(0.0, 1.0)

    // 2) Cross-correlazione onset envelope: attacchi musicali.
    val (onScores, onLag0) = xcorr(vEnv.onset, bEnv.onset)
    val onPeaks = topPeaks(onScores, onLag0, vEnv.hopSec, 4, 1.5)

    // Punteggio combinato ai picchi di entrambe.
    // Correlazione envelope frasi (energia lisciata 0,5 s, hop 0,1 s):
    // le pause/frasi della voce devono cadere sulle sezioni della base.
    fun phraseEnv(env: Envelope): FloatArray {
        val f = max(1, (0.1 / env.hopSec).roundToInt())
        val n = env.energy.size / f
        val raw = FloatArray(n) { i ->
            var s = 0f; for (k in 0 until f) s += env.energy[i * f + k]; s / f }
        val win = 5
        val out = FloatArray(n) { i ->
            var s = 0f; var c = 0
            for (k in -win..win) { val idx = i + k
                if (idx in 0 until n) { s += raw[idx]; c++ } }
            s / c }
        val mean = out.average().toFloat()
        for (i in out.indices) out[i] -= mean
        return out
    }
    val (envScores, envLag0) = xcorr(phraseEnv(vEnv), phraseEnv(bEnv))
    val envPeaks = topPeaks(envScores, envLag0, 0.1, 4, 1.5)
    val maxEnv = envPeaks.maxOfOrNull { it.second }?.toDouble() ?: 1.0

    val lagSet = LinkedHashSet<Double>()
    wavePeaks.forEach { lagSet.add(it.first) }
    onPeaks.forEach { lagSet.add(it.first) }
    envPeaks.forEach { lagSet.add(it.first) }
    // Anche ogni sezione base come possibile entrata voce.
    sections(bEnv).forEach { lagSet.add(it - voiceStart) }
    fun scoreAt(lagSec: Double, scores: FloatArray, lag0: Int, hop: Double): Double {
        val idx = (lagSec / hop).roundToInt() + lag0
        var best = 0.0
        for (k in -2..2) {
            val i = idx + k
            if (i in scores.indices) best = max(best, scores[i].toDouble())
        }
        return best
    }
    val maxWave = wavePeaks.maxOfOrNull { it.second }?.toDouble() ?: 1.0
    val maxOn = onPeaks.maxOfOrNull { it.second }?.toDouble() ?: 1.0
    val wWeight = if (residual > 0.03) (residual * 10).coerceIn(0.45, 0.80) else 0.15
    val scoredAll = lagSet.map { lag ->
        val w = scoreAt(lag, waveScores, waveLag0, 1.0 / 2000.0)
        val o = scoreAt(lag, onScores, onLag0, vEnv.hopSec)
        val e = scoreAt(lag, envScores, envLag0, 0.1)
        Triple(lag, w, o to e)
    }.sortedByDescending {
        (wWeight * it.second / max(1e-9, maxWave) +
            0.35 * it.third.first / max(1e-9, maxOn) +
            0.12 * it.third.second / max(1e-9, maxEnv)) / (wWeight + 0.47) }
    // Niente candidati quasi duplicati (stesso incastro ±0,75 s).
    val scored = ArrayList<Triple<Double, Double, Pair<Double, Double>>>()
    for (item in scoredAll) {
        if (scored.all { abs(it.first - item.first) > 0.75 }) scored.add(item)
        if (scored.size >= 3) break
    }
    fun combinedOf(t: Triple<Double, Double, Pair<Double, Double>>) =
        (wWeight * t.second / max(1e-9, maxWave) +
            0.35 * t.third.first / max(1e-9, maxOn) +
            0.12 * t.third.second / max(1e-9, maxEnv)) / (wWeight + 0.47)
    val bestCombined = scored.firstOrNull()?.let { combinedOf(it) } ?: 0.0
    for ((lag, w, oe) in scored) { val o = oe.first
        val combined = combinedOf(Triple(lag, w, oe))
        val rel = if (bestCombined > 0) combined / bestCombined else 0.0
        val absFactor = if (residual > 0.03)
            (maxWave * 10).coerceIn(0.35, 1.0)
        else (maxOn * 2.5).coerceIn(0.30, 0.80)
        val conf = (15 + 80 * rel * rel * absFactor).roundToInt()
            .coerceIn(5, 95)
        val entry = voiceStart + lag
        candidates.add(AlignCandidate(
            offsetSec = lag, confidence = conf,
            method = if (w > 0.03) "Residuo base nella voce + attacchi"
                     else "Attacchi musicali (onset)",
            explanation = "La voce entra a ${fmtTime(entry)} sulla base " +
                "(canto rilevato a ${fmtTime(voiceStart)} nella registrazione). " +
                if (w > 0.03) "Nella registrazione si sente la vecchia base: " +
                    "il confronto diretto è affidabile."
                else "Confronto sugli attacchi: ascolta in loop per confermare."))
    }

    // 3) DTW su onset: candidato indipendente.
    dtwOffset(vEnv, bEnv)?.let { (off, quality) ->
        if (candidates.all { abs(it.offsetSec - off) > 1.0 }) {
            candidates.add(AlignCandidate(
                offsetSec = off,
                confidence = (25 + 55 * quality).roundToInt().coerceIn(5, 85),
                method = "Allineamento sezioni (DTW)",
                explanation = "Le sezioni di voce e base si corrispondono " +
                    "con questo spostamento; voce a " +
                    "${fmtTime(voiceStart + off)} sulla base."))
        }
    }

    // 4) Euristica intro: prima sezione forte della base = entrata voce.
    val baseSections = sections(bEnv)
    val voiceSections = sections(vEnv)
    baseSections.filter { it > baseStart + 3 }
        .maxByOrNull { sec ->
            val lag = sec - voiceStart
            scoreAt(lag, onScores, onLag0, vEnv.hopSec) +
                scoreAt(lag, envScores, envLag0, 0.1)
        }?.let { sec ->
        val off = sec - voiceStart
        if (candidates.all { abs(it.offsetSec - off) > 1.0 }) {
            candidates.add(AlignCandidate(
                offsetSec = off, confidence = 30,
                method = "Fine intro base",
                explanation = "La base cambia sezione a ${fmtTime(sec)}: " +
                    "spesso è lì che entra la voce."))
        }
    }

    val advice = ArrayList<String>()
    if (residual > 0.03) advice.add(
        "Nella registrazione si sente la vecchia base: il primo candidato " +
        "è quasi certamente quello giusto, verifica solo ±100 ms a orecchio.")
    else advice.add(
        "Voce pulita: nessun residuo base da confrontare. I candidati " +
        "vengono dagli attacchi musicali: ascoltali in loop e scegli tu.")
    if (voiceStart < 1.0) advice.add(
        "La voce parte quasi subito: attento a non tagliare l'intro della " +
        "base, nel mix è inclusa prima dell'inizio della registrazione.")
    if (baseStart > 2.0) advice.add(
        "La base ha ${fmtTime(baseStart)} di silenzio/intro iniziale: " +
        "non confonderlo con l'entrata della voce.")
    if (abs(stretch) > 1.5) advice.add(
        "Tempi diversi (voce ~${voiceBpm.roundToInt()} BPM, base " +
        "~${baseBpm.roundToInt()} BPM): prova l'adattamento tempo " +
        "consigliato ${if (stretch > 0) "+" else ""}${"%.1f".format(stretch)}% " +
        "sulla base, senza cambio di tonalità. Oltre ±6% la qualità cala.")
    advice.add("Non fare: spostare la voce per inseguire la base sezione " +
        "per sezione se basta l'offset globale; usa i marcatori sezione " +
        "solo se la base deriva davvero.")

    return AlignAnalysis(
        voiceStartSec = voiceStart, baseStartSec = baseStart,
        voiceBpm = voiceBpm, baseBpm = baseBpm,
        suggestedStretchPercent = stretch,
        candidates = run {
            val sorted = candidates.sortedByDescending { it.confidence }
            val top = sorted.take(2)
            val alt = sorted.drop(2).firstOrNull {
                it.method.contains("DTW") || it.method.contains("intro") }
            (top + listOfNotNull(alt ?: sorted.getOrNull(2)))
                .sortedByDescending { it.confidence }
        },
        baseSectionsSec = baseSections, voiceSectionsSec = voiceSections,
        residualScore = residual, advice = advice)
}

// ---------- Time-stretch WSOLA originale ----------

/**
 * WSOLA: factor > 1 allunga (rallenta) senza cambiare tonalità,
 * factor < 1 accorcia. Qualità buona per ±12%; dichiarato in UI.
 */
fun wsolaStretch(a: PcmAudio, factor: Double): PcmAudio {
    if (abs(factor - 1.0) < 0.001 || a.frames == 0) return a.copy()
    val sr = a.sampleRate
    val win = when {
        sr >= 44100 -> 2048
        sr >= 22050 -> 1024
        else -> 512
    }
    val synHop = win / 4
    val anaHop = synHop / factor
    val tolerance = win / 2
    val outFrames = (a.frames * factor).roundToInt()
    val out = FloatArray(outFrames * a.channels)
    val window = FloatArray(win) { i ->
        (0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * i / (win - 1))).toFloat()
    }
    val norm = FloatArray(outFrames)
    var synPos = 0
    var anaPos = 0.0
    var first = true
    while (synPos + win <= outFrames) {
        var readPos = anaPos.roundToInt()
        if (!first) {
            // Cerca lo spostamento che meglio continua l'onda già scritta.
            val overlap = win - synHop
            var bestShift = 0; var bestScore = Double.NEGATIVE_INFINITY
            var shift = -tolerance
            while (shift <= tolerance) {
                val cand = readPos + shift
                if (cand >= 0 && cand + overlap < a.frames) {
                    var s = 0.0
                    var i = 0
                    while (i < overlap) {
                        val existing = out[(synPos + i) * a.channels]
                        val incoming = a.data[(cand + i) * a.channels]
                        s += existing.toDouble() * incoming
                        i += 4
                    }
                    if (s > bestScore) { bestScore = s; bestShift = shift }
                }
                shift += 8
            }
            readPos += bestShift
        }
        for (i in 0 until win) {
            val src = readPos + i
            if (src !in 0 until a.frames) continue
            val w = window[i]
            for (ch in 0 until a.channels)
                out[(synPos + i) * a.channels + ch] +=
                    a.data[src * a.channels + ch] * w
            norm[synPos + i] += w
        }
        first = false
        synPos += synHop
        anaPos += anaHop
        if (anaPos > a.frames) break
    }
    for (f in 0 until outFrames) {
        val n = norm[f]
        if (n > 0.25f) for (ch in 0 until a.channels)
            out[f * a.channels + ch] /= n
    }
    return PcmAudio(a.name, sr, a.channels, out)
}

// ---------- Render mix due tracce ----------

data class MixSettings(
    val offsetSec: Double,
    val voiceGainDb: Double = 0.0,
    val baseGainDb: Double = -3.0,
    val voiceMuted: Boolean = false,
    val baseMuted: Boolean = false,
    val soloVoice: Boolean = false,
    val soloBase: Boolean = false,
    val stretchPercent: Double = 0.0,
    val voiceStartSec: Double = 0.0,
    val includeIntro: Boolean = true,
    /** (tempoVoceSec, deltaOffsetSec) marcatori sezione, interpolati. */
    val sectionDeltas: List<Pair<Double, Double>> = emptyList(),
    val reverbMix: Double = 0.0, // 0 = niente; preset Karaoke in UI
)

/**
 * Render del mix voce+base su timeline voce (con intro base inclusa se
 * richiesta). Ritorna audio stereo e il tempo mix corrispondente a
 * voce t=0 (per cursore/selezione coerenti).
 */
fun renderMix(voice: PcmAudio, base: PcmAudio,
              s: MixSettings): Pair<PcmAudio, Double> {
    val sr = if (voice.sampleRate >= 48000 || base.sampleRate >= 48000)
        48000 else 44100
    var v = convertAudio(voice, sr, 2)
    if (s.reverbMix > 0.001) {
        v = applyReverb(v, 0, 0, size = 0.55, tailSec = 1.8,
            mix = s.reverbMix, damp = 0.45, predelayMs = 25.0,
            extendTail = true)
    }
    var b = convertAudio(base, sr, 2)
    val factor = 1.0 + s.stretchPercent / 100.0
    if (abs(s.stretchPercent) > 0.05) b = wsolaStretch(b, factor)
    // Offset nella timeline base stretchata, ancorato all'entrata voce.
    val offsetEff = (s.offsetSec + s.voiceStartSec) * factor - s.voiceStartSec
    val voiceDur = v.durationSec
    val baseEndOnVoice = b.durationSec - offsetEff
    val mixStartVoice = if (s.includeIntro) min(0.0, -offsetEff) else 0.0
    val mixEndVoice = max(voiceDur, baseEndOnVoice)
    val frames = max(1, ((mixEndVoice - mixStartVoice) * sr).roundToInt())
    val out = FloatArray(frames * 2)
    val vGain = if (s.voiceMuted || s.soloBase) 0.0 else dbToLin(s.voiceGainDb)
    val bGain = if (s.baseMuted || s.soloVoice) 0.0 else dbToLin(s.baseGainDb)
    val deltas = s.sectionDeltas.sortedBy { it.first }
    fun deltaAt(voiceTime: Double): Double {
        if (deltas.isEmpty()) return 0.0
        if (voiceTime <= deltas.first().first) return deltas.first().second
        if (voiceTime >= deltas.last().first) return deltas.last().second
        for (i in 0 until deltas.size - 1) {
            val (t0, d0) = deltas[i]; val (t1, d1) = deltas[i + 1]
            if (voiceTime in t0..t1) {
                val f = if (t1 > t0) (voiceTime - t0) / (t1 - t0) else 0.0
                // Interpolazione morbida (smoothstep) = crossfade temporale.
                val sm = f * f * (3 - 2 * f)
                return d0 + (d1 - d0) * sm
            }
        }
        return 0.0
    }
    for (f in 0 until frames) {
        val voiceTime = mixStartVoice + f.toDouble() / sr
        val vf = (voiceTime * sr).roundToInt()
        if (vf in 0 until v.frames) {
            out[f * 2] += (v.data[vf * 2] * vGain).toFloat()
            out[f * 2 + 1] += (v.data[vf * 2 + 1] * vGain).toFloat()
        }
        val baseTime = voiceTime + offsetEff + deltaAt(voiceTime) * factor
        val bf = baseTime * sr
        val b0 = bf.toInt()
        if (b0 in 0 until b.frames - 1) {
            val frac = (bf - b0).toFloat()
            for (ch in 0..1) {
                val s0 = b.data[b0 * 2 + ch]; val s1 = b.data[(b0 + 1) * 2 + ch]
                out[f * 2 + ch] += ((s0 + (s1 - s0) * frac) * bGain).toFloat()
            }
        }
    }
    // Limiter sicurezza dolce sul mix: niente clipping a sorpresa.
    val (limited, _) = safetyLimit(
        PcmAudio("Mix ${voice.name} + ${base.name}", sr, 2, out), -1.0)
    return limited to -mixStartVoice
}
