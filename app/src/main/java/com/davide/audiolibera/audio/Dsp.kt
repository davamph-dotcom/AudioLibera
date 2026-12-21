package com.davide.audiolibera.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Elaborazioni DSP originali AudioLibera. Tutte ritornano nuovi array. */

// ---------- FFT iterativa radix-2 ----------

fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j or bit
        if (i < j) {
            var t = re[i]; re[i] = re[j]; re[j] = t
            t = im[i]; im[i] = im[j]; im[j] = t
        }
    }
    var len = 2
    while (len <= n) {
        val ang = 2 * PI / len * if (inverse) 1 else -1
        val wr = cos(ang); val wi = sin(ang)
        for (i in 0 until n step len) {
            var cwr = 1.0; var cwi = 0.0
            for (k in 0 until len / 2) {
                val ur = re[i + k]; val ui = im[i + k]
                val vr = re[i + k + len / 2] * cwr - im[i + k + len / 2] * cwi
                val vi = re[i + k + len / 2] * cwi + im[i + k + len / 2] * cwr
                re[i + k] = ur + vr; im[i + k] = ui + vi
                re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                val nwr = cwr * wr - cwi * wi; cwi = cwr * wi + cwi * wr; cwr = nwr
            }
        }
        len = len shl 1
    }
    if (inverse) for (i in 0 until n) { re[i] /= n; im[i] /= n }
}

/** Spettro medio (dB) di un segmento mono, per il grafico analisi. */
fun spectrumDb(mono: FloatArray, fftSize: Int = 4096): FloatArray {
    val bins = fftSize / 2
    val acc = DoubleArray(bins); var count = 0
    var start = 0
    while (start + fftSize <= mono.size || (count == 0 && mono.isNotEmpty())) {
        val re = DoubleArray(fftSize); val im = DoubleArray(fftSize)
        for (i in 0 until fftSize) {
            val idx = start + i
            val v = if (idx < mono.size) mono[idx].toDouble() else 0.0
            val w = 0.5 - 0.5 * cos(2 * PI * i / (fftSize - 1))
            re[i] = v * w
        }
        fft(re, im, false)
        for (b in 0 until bins) acc[b] += sqrt(re[b] * re[b] + im[b] * im[b])
        count++
        if (start + fftSize > mono.size) break
        start += fftSize / 2
    }
    return FloatArray(bins) {
        (20 * kotlin.math.log10(acc[it] / max(1, count) / (fftSize / 4.0) + 1e-12)).toFloat()
    }
}

// ---------- Riduzione rumore spettrale con profilo (stile Audacity) ----------

/**
 * Profilo = magnitudine media per bin dal segmento di solo rumore.
 * Guadagno per bin: max(1 - forza*profilo/magnitudine, pavimento),
 * con lisciamento temporale/frequenza per ridurre il musical noise.
 */
fun spectralDenoiseChannel(
    input: FloatArray, noiseProfile: FloatArray,
    strengthDb: Double, sensitivity: Double, floorDb: Double,
    onProgress: (Float) -> Unit = {},
): FloatArray {
    val fftSize = 2048; val hop = 512
    val bins = fftSize / 2 + 1
    val window = DoubleArray(fftSize) { 0.5 - 0.5 * cos(2 * PI * it / (fftSize - 1)) }
    // FIX v1.1 (bug distorsione Davide): senza padding, ai primi campioni la
    // norma overlap-add è ~0 e out/norm esplodeva (misurato picco 83x, +38dB,
    // al campione 4). Padding di una finestra per lato: la zona utile ha
    // norma costante, i bordi instabili cadono nel padding scartato.
    val pad = fftSize
    val padded = FloatArray(input.size + 2 * pad)
    input.copyInto(padded, pad)
    val out = DoubleArray(padded.size + fftSize)
    val norm = DoubleArray(padded.size + fftSize)
    // strengthDb = riduzione massima dichiarata: il guadagno non scende mai
    // sotto il pavimento e la sottrazione è proporzionale alla sensibilità,
    // non 5x il profilo come in v1.0 (svuotava le armoniche della voce).
    val floor = dbToLin(-abs(strengthDb)).coerceAtLeast(dbToLin(floorDb))
    val prevGain = DoubleArray(bins) { 1.0 }
    var pos = 0; var frame = 0
    val totalFrames = max(1, padded.size / hop)
    while (pos < padded.size) {
        val re = DoubleArray(fftSize); val im = DoubleArray(fftSize)
        for (i in 0 until fftSize) {
            val idx = pos + i
            re[i] = (if (idx < padded.size) padded[idx].toDouble() else 0.0) * window[i]
        }
        fft(re, im, false)
        val gains = DoubleArray(bins)
        for (b in 0 until bins) {
            val mag = sqrt(re[b] * re[b] + im[b] * im[b])
            val noise = if (b < noiseProfile.size) noiseProfile[b].toDouble() else 0.0
            // Sensibilità 0..1 -> sottrazione 0.6..1.6 volte il profilo.
            val est = noise * (0.6 + sensitivity)
            var g = if (mag > 1e-12) 1.0 - est / mag else floor
            g = g.coerceIn(floor, 1.0)
            // Lisciamento temporale
            g = 0.6 * prevGain[b] + 0.4 * g
            gains[b] = g; prevGain[b] = g
        }
        // Lisciamento in frequenza (3 bin)
        val smooth = gains.copyOf()
        for (b in 1 until bins - 1)
            smooth[b] = (gains[b - 1] + 2 * gains[b] + gains[b + 1]) / 4
        for (b in 0 until fftSize) {
            val bin = if (b <= fftSize / 2) b else fftSize - b
            re[b] *= smooth[bin]; im[b] *= smooth[bin]
        }
        fft(re, im, true)
        for (i in 0 until fftSize) {
            out[pos + i] += re[i] * window[i]
            norm[pos + i] += window[i] * window[i]
        }
        pos += hop; frame++
        if (frame % 50 == 0) onProgress(frame.toFloat() / totalFrames)
    }
    // Solo la zona utile (dopo il padding): norma piena e costante.
    // Soglia di sicurezza: mai dividere per una norma quasi zero.
    return FloatArray(input.size) {
        val idx = it + pad
        if (norm[idx] > 0.25) (out[idx] / norm[idx]).toFloat() else input[it]
    }
}

/** Profilo di rumore: magnitudine media STFT del segmento selezionato. */
fun noiseProfile(mono: FloatArray): FloatArray {
    val fftSize = 2048; val hop = 512; val bins = fftSize / 2 + 1
    val window = DoubleArray(fftSize) { 0.5 - 0.5 * cos(2 * PI * it / (fftSize - 1)) }
    val acc = DoubleArray(bins); var count = 0; var pos = 0
    if (mono.size < fftSize) {
        val re = DoubleArray(fftSize); val im = DoubleArray(fftSize)
        for (i in mono.indices) re[i] = mono[i] * window[i]
        fft(re, im, false)
        return FloatArray(bins) { sqrt(re[it] * re[it] + im[it] * im[it]).toFloat() }
    }
    while (pos + fftSize <= mono.size) {
        val re = DoubleArray(fftSize); val im = DoubleArray(fftSize)
        for (i in 0 until fftSize) re[i] = mono[pos + i] * window[i]
        fft(re, im, false)
        for (b in 0 until bins) acc[b] += sqrt(re[b] * re[b] + im[b] * im[b])
        count++; pos += hop
    }
    return FloatArray(bins) { (acc[it] / max(1, count)).toFloat() }
}

// ---------- Declipping / anti-saturazione ----------

/**
 * Ripara i tratti saturi (|x|>=soglia) con interpolazione cubica di Hermite
 * tra i campioni sani ai bordi, usando le derivate locali. intensity 0..1
 * miscela tra originale e ricostruzione (che può superare 1.0: è il punto,
 * poi si normalizza/limita). Ritorna anche il conteggio riparato.
 */
fun declipChannel(input: FloatArray, threshold: Float, intensity: Float): Pair<FloatArray, Int> {
    val out = input.copyOf()
    var repaired = 0; var i = 0
    val n = input.size
    while (i < n) {
        if (abs(input[i]) >= threshold) {
            var end = i
            while (end < n && abs(input[end]) >= threshold) end++
            // Tratto saturo [i, end). Bordi sani: i-1 e end.
            val x0 = i - 1; val x1 = end
            if (x0 >= 0 && x1 < n && end - i <= 4096) {
                val y0 = input[x0].toDouble(); val y1 = input[x1].toDouble()
                val m0 = if (x0 > 0) (input[x0] - input[x0 - 1]).toDouble() else 0.0
                val m1 = if (x1 < n - 1) (input[x1 + 1] - input[x1]).toDouble() else 0.0
                val len = (x1 - x0).toDouble()
                for (k in i until end) {
                    val t = (k - x0) / len
                    val t2 = t * t; val t3 = t2 * t
                    val h00 = 2 * t3 - 3 * t2 + 1; val h10 = t3 - 2 * t2 + t
                    val h01 = -2 * t3 + 3 * t2; val h11 = t3 - t2
                    val v = h00 * y0 + h10 * len * m0 + h01 * y1 + h11 * len * m1
                    // La ricostruzione deve stare oltre la soglia dal lato giusto
                    val sign = if (input[k] >= 0) 1.0 else -1.0
                    val target = sign * max(abs(v), threshold.toDouble())
                    out[k] = (input[k] * (1 - intensity) + target * intensity).toFloat()
                    repaired++
                }
            }
            i = end
        } else i++
    }
    return out to repaired
}

/** Soft limiter anti-saturazione: ginocchio morbido sopra la soglia dB. */
fun softLimitChannel(input: FloatArray, ceilingDb: Double): FloatArray {
    val ceiling = dbToLin(ceilingDb)
    return FloatArray(input.size) {
        val x = input[it].toDouble()
        val ax = abs(x)
        if (ax <= ceiling * 0.7) x.toFloat()
        else {
            val over = (ax - ceiling * 0.7) / (ceiling * 0.3)
            val y = ceiling * 0.7 + ceiling * 0.3 * tanh(over)
            (if (x >= 0) y else -y).toFloat()
        }
    }
}

// ---------- Biquad: EQ 5 bande, passa-alto ----------

class Biquad(private val b0: Double, private val b1: Double, private val b2: Double,
             private val a1: Double, private val a2: Double) {
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
    fun process(x: FloatArray): FloatArray {
        val y = FloatArray(x.size)
        for (i in x.indices) {
            val v = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            y[i] = v.toFloat(); x2 = x1; x1 = x[i].toDouble(); y2 = y1; y1 = v
        }
        return y
    }
}

fun peaking(sr: Int, freq: Double, gainDb: Double, q: Double = 1.0): Biquad {
    val a = 10.0.pow(gainDb / 40.0)
    val w = 2 * PI * freq / sr; val alpha = sin(w) / (2 * q); val cw = cos(w)
    val b0 = 1 + alpha * a; val b1 = -2 * cw; val b2 = 1 - alpha * a
    val a0 = 1 + alpha / a; val a1 = -2 * cw; val a2 = 1 - alpha / a
    return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
}
fun lowShelf(sr: Int, freq: Double, gainDb: Double): Biquad {
    val a = 10.0.pow(gainDb / 40.0); val w = 2 * PI * freq / sr
    val alpha = sin(w) / 2 * sqrt(2.0); val cw = cos(w); val sq = 2 * sqrt(a) * alpha
    val b0 = a * ((a + 1) - (a - 1) * cw + sq)
    val b1 = 2 * a * ((a - 1) - (a + 1) * cw)
    val b2 = a * ((a + 1) - (a - 1) * cw - sq)
    val a0 = (a + 1) + (a - 1) * cw + sq
    val a1 = -2 * ((a - 1) + (a + 1) * cw)
    val a2 = (a + 1) + (a - 1) * cw - sq
    return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
}
fun highShelf(sr: Int, freq: Double, gainDb: Double): Biquad {
    val a = 10.0.pow(gainDb / 40.0); val w = 2 * PI * freq / sr
    val alpha = sin(w) / 2 * sqrt(2.0); val cw = cos(w); val sq = 2 * sqrt(a) * alpha
    val b0 = a * ((a + 1) + (a - 1) * cw + sq)
    val b1 = -2 * a * ((a - 1) + (a + 1) * cw)
    val b2 = a * ((a + 1) + (a - 1) * cw - sq)
    val a0 = (a + 1) - (a - 1) * cw + sq
    val a1 = 2 * ((a - 1) - (a + 1) * cw)
    val a2 = (a + 1) - (a - 1) * cw - sq
    return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
}
fun highPass(sr: Int, freq: Double, q: Double = 0.707): Biquad {
    val w = 2 * PI * freq / sr; val alpha = sin(w) / (2 * q); val cw = cos(w)
    val b0 = (1 + cw) / 2; val b1 = -(1 + cw); val b2 = (1 + cw) / 2
    val a0 = 1 + alpha; val a1 = -2 * cw; val a2 = 1 - alpha
    return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
}

val EQ_FREQS = doubleArrayOf(60.0, 250.0, 1000.0, 4000.0, 12000.0)
fun eqChannel(input: FloatArray, sr: Int, gainsDb: DoubleArray): FloatArray {
    var x = input
    for (i in EQ_FREQS.indices) {
        if (abs(gainsDb[i]) < 0.01) continue
        val f = min(EQ_FREQS[i], sr * 0.45)
        x = when (i) {
            0 -> lowShelf(sr, f, gainsDb[i])
            EQ_FREQS.size - 1 -> highShelf(sr, f, gainsDb[i])
            else -> peaking(sr, f, gainsDb[i])
        }.process(x)
    }
    return x
}

// ---------- Compressore / limiter / gate ----------

fun compressorChannel(input: FloatArray, sr: Int, thresholdDb: Double,
                      ratio: Double, attackMs: Double, releaseMs: Double,
                      makeupDb: Double): FloatArray {
    val out = FloatArray(input.size)
    val att = exp(-1.0 / (attackMs / 1000 * sr))
    val rel = exp(-1.0 / (releaseMs / 1000 * sr))
    val makeup = dbToLin(makeupDb)
    var env = 0.0
    var gainSmooth = 1.0
    for (i in input.indices) {
        val level = abs(input[i].toDouble())
        env = if (level > env) att * env + (1 - att) * level
              else rel * env + (1 - rel) * level
        val envDb = linToDb(env)
        val gainDb = if (envDb > thresholdDb)
            (thresholdDb + (envDb - thresholdDb) / ratio) - envDb else 0.0
        // FIX v1.1: guadagno lisciato (attack/release sul gain, non solo
        // sull'inviluppo): senza, la modulazione campione-campione distorce
        // soprattutto le basse frequenze.
        val target = dbToLin(gainDb)
        val coeff = if (target < gainSmooth) att else rel
        gainSmooth = coeff * gainSmooth + (1 - coeff) * target
        out[i] = (input[i] * gainSmooth * makeup).toFloat()
    }
    return out
}

fun limiterChannel(input: FloatArray, sr: Int, ceilingDb: Double): FloatArray {
    val ceiling = dbToLin(ceilingDb)
    val out = FloatArray(input.size)
    val rel = exp(-1.0 / (0.1 * sr))
    var gain = 1.0
    for (i in input.indices) {
        val level = abs(input[i].toDouble())
        val target = if (level > ceiling) ceiling / level else 1.0
        gain = if (target < gain) target else rel * gain + (1 - rel) * target
        out[i] = (input[i] * min(gain, 1.0)).toFloat()
            .coerceIn(-ceiling.toFloat(), ceiling.toFloat())
    }
    return out
}

/** Gate dolce: sotto soglia attenua con attacco/rilascio, non taglia di netto. */
fun gateChannel(input: FloatArray, sr: Int, thresholdDb: Double,
                reductionDb: Double): FloatArray {
    val thr = dbToLin(thresholdDb); val floor = dbToLin(-reductionDb)
    val att = exp(-1.0 / (0.005 * sr)); val rel = exp(-1.0 / (0.15 * sr))
    val out = FloatArray(input.size)
    var env = 0.0; var gain = 1.0
    for (i in input.indices) {
        val level = abs(input[i].toDouble())
        env = if (level > env) att * env + (1 - att) * level
              else rel * env + (1 - rel) * level
        val target = if (env >= thr) 1.0 else floor
        gain = if (target > gain) att * gain + (1 - att) * target
               else rel * gain + (1 - rel) * target
        out[i] = (input[i] * gain).toFloat()
    }
    return out
}

// ---------- Operazioni su selezione / tutto (interleaved) ----------

/**
 * Applica una trasformazione per canale all'intervallo [start,end) frame.
 * FIX v1.1: crossfade di ~5 ms ai bordi (quando la selezione non tocca
 * inizio/fine file): in v1.0 il salto netto ai bordi (stato filtro a zero,
 * guadagno diverso) produceva click/distorsione misurata (salto max
 * campione-campione 0.34 contro 0.03 dell'originale).
 */
fun applyRange(a: PcmAudio, start: Int, end: Int, crossfade: Boolean = true,
               transform: (FloatArray) -> FloatArray): PcmAudio {
    val s = start.coerceIn(0, a.frames); val e = end.coerceIn(s, a.frames)
    val out = a.data.copyOf()
    val fade = if (crossfade) min(a.sampleRate / 200, (e - s) / 4) else 0
    for (c in 0 until a.channels) {
        val seg = FloatArray(e - s) { a.data[(s + it) * a.channels + c] }
        val done = transform(seg)
        for (i in done.indices) {
            var v = done[i]
            if (fade > 0) {
                if (s > 0 && i < fade) {
                    val t = i.toFloat() / fade
                    v = seg[i] * (1 - t) + v * t
                }
                if (e < a.frames && i >= done.size - fade) {
                    val t = (done.size - 1 - i).toFloat() / fade
                    v = seg[i] * (1 - t) + v * t
                }
            }
            out[(s + i) * a.channels + c] = v
        }
    }
    return a.copy(data = out)
}

/** Picco lineare e % campioni oltre soglia, per avvisi pre-applicazione. */
fun peakOf(a: PcmAudio): Float {
    var p = 0f; for (v in a.data) p = max(p, abs(v)); return p
}
fun clipPercentOf(a: PcmAudio, threshold: Float = 0.999f): Double {
    if (a.data.isEmpty()) return 0.0
    var n = 0; for (v in a.data) if (abs(v) >= threshold) n++
    return n * 100.0 / a.data.size
}

/**
 * Limiter di sicurezza: se il picco supera il tetto, limita a -1 dB.
 * FIX v1.1: in v1.0 declip/EQ/guadagno/makeup potevano lasciare picchi
 * >0 dB (misurati +2.8..+6 dB) e il player li tagliava di netto:
 * distorsione dura. Ritorna (audio, piccoPrimaDb) ; piccoPrimaDb <= tetto
 * significa nessun intervento.
 */
fun safetyLimit(a: PcmAudio, ceilingDb: Double = -1.0): Pair<PcmAudio, Double> {
    val peak = peakOf(a)
    val peakDb = linToDb(peak.toDouble())
    if (peakDb <= ceilingDb) return a to peakDb
    val limited = applyAll(a) { seg -> limiterChannel(seg, a.sampleRate, ceilingDb) }
    return limited to peakDb
}

fun applyAll(a: PcmAudio, transform: (FloatArray) -> FloatArray): PcmAudio =
    applyRange(a, 0, a.frames, crossfade = false, transform = transform)

fun fadeRange(a: PcmAudio, start: Int, end: Int, fadeIn: Boolean,
              curve: Int): PcmAudio {
    // curve: 0 lineare, 1 coseno (equal power), 2 esponenziale
    return applyRange(a, start, end, crossfade = false) { seg ->
        FloatArray(seg.size) { i ->
            val t = if (seg.size <= 1) 1.0 else i.toDouble() / (seg.size - 1)
            val g = when (curve) {
                1 -> sin(t * PI / 2)
                2 -> t * t
                else -> t
            }
            (seg[i] * if (fadeIn) g else 1 - g).toFloat()
        }
    }
}

fun normalizePeak(a: PcmAudio, targetDb: Double): PcmAudio {
    var peak = 0f
    for (v in a.data) peak = max(peak, abs(v))
    if (peak <= 0f) return a
    val g = (dbToLin(targetDb) / peak).toFloat()
    return a.copy(data = FloatArray(a.data.size) { a.data[it] * g })
}

fun normalizeRms(a: PcmAudio, targetDb: Double): PcmAudio {
    var sum = 0.0
    for (v in a.data) sum += v.toDouble() * v
    val rms = sqrt(sum / max(1, a.data.size))
    if (rms <= 0) return a
    val g = (dbToLin(targetDb) / rms).toFloat()
    return a.copy(data = FloatArray(a.data.size) { a.data[it] * g })
}

fun removeDc(a: PcmAudio): PcmAudio {
    val out = a.data.copyOf()
    for (c in 0 until a.channels) {
        var sum = 0.0
        for (f in 0 until a.frames) sum += a.data[f * a.channels + c]
        val mean = (sum / max(1, a.frames)).toFloat()
        for (f in 0 until a.frames) out[f * a.channels + c] -= mean
    }
    return a.copy(data = out)
}

// ---------- Riverbero algoritmico originale (stile Schroeder/Freeverb) ----------
// Scritto da zero: 8 filtri comb paralleli con passa-basso nel feedback +
// 4 allpass in serie, per canale con spread stereo. Nessuna IR copiata.

private class CombFilter(delay: Int, private val feedback: Float,
                         private val damp: Float) {
    private val buf = FloatArray(max(1, delay))
    private var idx = 0
    private var lowState = 0f
    fun process(input: Float): Float {
        val out = buf[idx]
        lowState = out * (1f - damp) + lowState * damp
        buf[idx] = input + lowState * feedback
        idx = if (idx + 1 >= buf.size) 0 else idx + 1
        return out
    }
}

private class AllpassFilter(delay: Int, private val gain: Float = 0.5f) {
    private val buf = FloatArray(max(1, delay))
    private var idx = 0
    fun process(input: Float): Float {
        val buffered = buf[idx]
        val out = -input + buffered
        buf[idx] = input + buffered * gain
        idx = if (idx + 1 >= buf.size) 0 else idx + 1
        return out
    }
}

/**
 * Solo segnale bagnato del riverbero (stessa lunghezza + coda extra).
 * size 0..1 dimensione ambiente; tailSec durata coda (RT60 approssimato);
 * damp 0..1 smorzamento alti; predelayMs ritardo prima della coda.
 */
fun reverbWet(a: PcmAudio, size: Double, tailSec: Double, damp: Double,
              predelayMs: Double, extraTailSec: Double): PcmAudio {
    val sr = a.sampleRate
    val extra = (extraTailSec * sr).toInt()
    val frames = a.frames + extra
    val out = FloatArray(frames * a.channels)
    val combBase = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    val apBase = intArrayOf(556, 441, 341, 225)
    val scale = sr / 44100.0 * (0.65 + 0.7 * size.coerceIn(0.0, 1.0))
    val pre = (predelayMs / 1000.0 * sr).toInt()
    val dampC = (damp.coerceIn(0.0, 0.95) * 0.6).toFloat()
    for (ch in 0 until a.channels) {
        val spread = if (ch == 1) 23 else 0 // spread stereo in campioni
        val combs = combBase.map { base ->
            val d = max(1, (base * scale).toInt() + spread)
            // feedback da RT60: dopo tailSec il segnale cala di 60 dB
            // *1.8 compensa la perdita del passa-basso nel loop
            val fb = Math.pow(10.0, -3.0 * (d.toDouble() / sr) /
                max(0.1, tailSec * 1.8)).toFloat().coerceIn(0f, 0.98f)
            CombFilter(d, fb, dampC)
        }
        val allpasses = apBase.map { base ->
            AllpassFilter(max(1, (base * scale).toInt() + spread / 2))
        }
        for (f in 0 until frames) {
            val src = f - pre
            val input = if (src in 0 until a.frames)
                a.data[src * a.channels + ch] * 0.35f else 0f
            var wet = 0f
            for (c in combs) wet += c.process(input)
            wet /= combs.size
            for (ap in allpasses) wet = ap.process(wet)
            out[f * a.channels + ch] = wet * 2.2f
        }
    }
    return PcmAudio(a.name, sr, a.channels, out)
}

/**
 * Riverbero con mix secco/bagnato. Se c'è una selezione, il bagnato entra
 * solo lì (fade 10 ms ai bordi, coda troncata alla fine selezione,
 * dichiarato in UI). Senza selezione e con extendTail, il file si allunga
 * della coda (fade finale 50 ms).
 */
fun applyReverb(a: PcmAudio, selStart: Int, selEnd: Int, size: Double,
                tailSec: Double, mix: Double, damp: Double,
                predelayMs: Double, extendTail: Boolean): PcmAudio {
    val hasSel = selEnd > selStart
    val extra = if (!hasSel && extendTail) min(tailSec, 8.0) else 0.0
    val wet = reverbWet(a, size, tailSec, damp, predelayMs, extra)
    val frames = wet.frames
    val out = FloatArray(frames * a.channels)
    val m = mix.coerceIn(0.0, 1.0).toFloat()
    val fade = max(1, a.sampleRate / 100)
    for (f in 0 until frames) {
        val dry = if (f < a.frames) 1f else 0f
        var mask = 1f
        if (hasSel) {
            mask = when {
                f < selStart || f >= selEnd -> 0f
                f < selStart + fade -> (f - selStart).toFloat() / fade
                f > selEnd - fade -> (selEnd - f).toFloat() / fade
                else -> 1f
            }
        }
        // fade finale sulla coda estesa per non troncare di netto
        var tailFade = 1f
        val tailFadeLen = a.sampleRate / 20
        if (extra > 0 && f > frames - tailFadeLen)
            tailFade = (frames - f).toFloat() / tailFadeLen
        for (ch in 0 until a.channels) {
            val d = if (f < a.frames) a.data[f * a.channels + ch] else 0f
            val w = wet.data[f * a.channels + ch]
            out[f * a.channels + ch] =
                d * (1f - m * mask) + w * m * mask * tailFade
        }
    }
    return PcmAudio(a.name, a.sampleRate, a.channels, out)
}

// ---------- Eco / Delay originale ----------

/**
 * Eco stereo: ripetizioni ogni delayMs, feedback 0..0.85 (oltre
 * auto-oscilla: limitato), mix, filtro passa-basso sulle ripetizioni
 * (dampHz). Selezione/estensione coda come il riverbero.
 */
fun applyDelay(a: PcmAudio, selStart: Int, selEnd: Int, delayMs: Double,
               feedback: Double, mix: Double, dampHz: Double,
               extendTail: Boolean): PcmAudio {
    val sr = a.sampleRate
    val delay = max(1, (delayMs / 1000.0 * sr).toInt())
    val fb = feedback.coerceIn(0.0, 0.85).toFloat()
    val hasSel = selEnd > selStart
    // coda: finché le ripetizioni calano sotto -60 dB, max 8 s
    var tailSec = 0.0
    if (!hasSel && extendTail && fb > 0.01f) {
        val reps = (ln(0.001) / ln(fb.toDouble())).coerceIn(1.0, 40.0)
        tailSec = min(8.0, reps * delayMs / 1000.0)
    }
    val frames = a.frames + (tailSec * sr).toInt()
    val out = FloatArray(frames * a.channels)
    val m = mix.coerceIn(0.0, 1.0).toFloat()
    // coefficiente passa-basso 1 polo per le ripetizioni
    val alpha = (1.0 - exp(-2.0 * PI * dampHz.coerceIn(200.0, 18000.0) / sr))
        .toFloat().coerceIn(0.01f, 1f)
    val fade = max(1, sr / 100)
    for (ch in 0 until a.channels) {
        val line = FloatArray(delay)
        var idx = 0
        var lowState = 0f
        for (f in 0 until frames) {
            val dryIn = if (f < a.frames) a.data[f * a.channels + ch] else 0f
            var mask = 1f
            if (hasSel) {
                mask = when {
                    f < selStart || f >= selEnd -> 0f
                    f < selStart + fade -> (f - selStart).toFloat() / fade
                    f > selEnd - fade -> (selEnd - f).toFloat() / fade
                    else -> 1f
                }
            }
            val echoed = line[idx]
            lowState += alpha * (echoed - lowState)
            line[idx] = dryIn * mask + lowState * fb
            idx = if (idx + 1 >= delay) 0 else idx + 1
            var tailFade = 1f
            val tailFadeLen = sr / 20
            if (tailSec > 0 && f > frames - tailFadeLen)
                tailFade = (frames - f).toFloat() / tailFadeLen
            out[f * a.channels + ch] =
                dryIn * (1f - m * mask) + echoed * m * mask * tailFade
        }
    }
    return PcmAudio(a.name, sr, a.channels, out)
}

// ---------- Meter e guadagno automatico dolce (logica pura, testabile) ----------

data class MeterStats(val peakDb: Double, val rmsDb: Double, val clipSamples: Int)

fun meterStats(samples: FloatArray, count: Int = samples.size): MeterStats {
    var peak = 0f; var sumSq = 0.0; var clips = 0
    val n = min(count, samples.size)
    for (i in 0 until n) {
        val v = samples[i]; val av = abs(v)
        if (av > peak) peak = av
        sumSq += v.toDouble() * v
        if (av >= 0.999f) clips++
    }
    return MeterStats(linToDb(peak.toDouble()),
        linToDb(sqrt(sumSq / max(1, n))), clips)
}

/**
 * Guadagno automatico dolce: target picco circa -9 dB, movimenti lenti
 * (max 1.5 dB/s in salita, 6 dB/s in discesa se vicino al clip), zona
 * morta 1 dB, limiti -24..+24 dB. Niente pumping. NOTA onesta: è
 * guadagno digitale dopo il convertitore: non recupera la saturazione
 * già avvenuta nel microfono/ADC.
 */
class AutoGain(private val targetDb: Double = -9.0) {
    var gainDb = 0.0; private set
    fun reset(startDb: Double = 0.0) { gainDb = startDb.coerceIn(-24.0, 24.0) }
    /** peakDb misurato DOPO il guadagno corrente. Ritorna il nuovo guadagno. */
    fun update(peakDb: Double, dtSec: Double, clipped: Boolean): Double {
        if (peakDb < -55) return gainDb // silenzio: non inseguire il rumore
        val err = targetDb - peakDb
        gainDb += when {
            clipped || peakDb > -2.0 -> -6.0 * dtSec
            err > 1.0 -> min(err, 1.5 * dtSec)
            err < -1.0 -> max(err, -3.0 * dtSec)
            else -> 0.0
        }
        gainDb = gainDb.coerceIn(-24.0, 24.0)
        return gainDb
    }
}

/**
 * Protezione picchi intelligente in registrazione (DSP locale, non IA):
 * look-ahead ~8 ms, se il picco previsto supera la soglia riduce il
 * guadagno in modo rapido e morbido solo su quel tratto (attack/release
 * musicali), poi ritorna graduale. Trend detection: picchi in crescita
 * verso il massimo abbassano il guadagno base e accendono l'avviso.
 * Limiter trasparente opzionale a -1 dB come ultima rete.
 * Onestà: agisce sul segnale digitale dopo l'ADC; se il microfono
 * satura prima dell'app, serve headroom fisico.
 */
class PeakProtector(
    private val sampleRate: Int,
    private val channels: Int,
    thresholdDb: Double = -3.0,
    private val safetyLimiter: Boolean = true,
) {
    var thresholdDb = thresholdDb
    private val lookahead = max(1, (sampleRate * 0.008).toInt()) // 8 ms
    private val delayLine = FloatArray(lookahead * channels)
    private var delayIdx = 0
    private var gain = 1.0
    var gainReductionDb = 0.0; private set
    var baseGainDb = 0.0; private set
    var trendWarning = false; private set
    private val recentPeaks = ArrayDeque<Double>()
    private var framesSeen = 0L
    private var trendCounter = 0

    /** Processa chunk interleaved, ritorna chunk protetto (ritardato 8 ms). */
    fun process(input: FloatArray, count: Int): FloatArray {
        val out = FloatArray(count)
        val ceiling = dbToLin(thresholdDb) * 0.95
        val attackCoef = 1.0 - exp(-1.0 / (0.0003 * sampleRate)) // ~0.3 ms
        val releaseCoef = 1.0 - exp(-1.0 / (0.150 * sampleRate)) // ~150 ms
        var chunkPeak = 0.0
        var i = 0
        while (i < count) {
            // picco in arrivo (look-ahead: il campione che entra ora
            // uscirà tra 8 ms, il guadagno ha tempo di scendere)
            var inPeak = 0.0
            for (c in 0 until channels) {
                val v = abs(input[i + c].toDouble())
                if (v > inPeak) inPeak = v
            }
            if (inPeak > chunkPeak) chunkPeak = inPeak
            val baseLin = dbToLin(baseGainDb)
            val target = if (inPeak * baseLin > ceiling)
                ceiling / (inPeak * baseLin) else 1.0
            gain += (target - gain) * if (target < gain) attackCoef else releaseCoef
            for (c in 0 until channels) {
                val delayed = delayLine[delayIdx * channels + c]
                delayLine[delayIdx * channels + c] = input[i + c]
                var v = delayed * baseLin * gain
                if (safetyLimiter) {
                    val ceil = dbToLin(-1.0)
                    if (abs(v) > ceil) v = tanh(v / ceil) * ceil
                }
                out[i + c] = v.toFloat()
            }
            delayIdx = if (delayIdx + 1 >= lookahead) 0 else delayIdx + 1
            i += channels
            framesSeen++
        }
        gainReductionDb = linToDb(gain).coerceAtMost(0.0)
        // trend: picchi recenti in crescita e vicini alla soglia
        recentPeaks.addLast(linToDb(chunkPeak))
        if (recentPeaks.size > 40) recentPeaks.removeFirst()
        trendCounter++
        if (recentPeaks.size >= 20 && trendCounter >= 6) {
            trendCounter = 0
            val first = recentPeaks.take(10).average()
            val last = recentPeaks.takeLast(10).average()
            trendWarning = last > first + 4.0 && last > thresholdDb - 6.0
            if (trendWarning && baseGainDb > -12.0) baseGainDb -= 0.5
            else if (!trendWarning && baseGainDb < 0.0 &&
                last < thresholdDb - 12.0) baseGainDb += 0.1
        }
        return out
    }
}

/**
 * Tonalità/tempo (Fase 2): processa selezione o tutto il file con il motore
 * WSOLA+resample [PitchTempo]. Con selezione, il segmento processato viene
 * reinserito con crossfade 10 ms ai giunti; se il tempo cambia la durata,
 * il file si allunga/accorcia di conseguenza (dichiarato in UI).
 */
fun pitchTempoSegment(a: PcmAudio, selStart: Int, selEnd: Int,
                      semitones: Int, tempoPercent: Int): PcmAudio {
    val hasSel = selEnd > selStart
    val start = if (hasSel) selStart.coerceIn(0, a.frames) else 0
    val end = if (hasSel) selEnd.coerceIn(start, a.frames) else a.frames
    val seg = a.data.copyOfRange(start * a.channels, end * a.channels)
    val processed = PitchTempo.processInterleaved(
        seg, a.channels, a.sampleRate, semitones, tempoPercent / 100.0)
    return a.copy(data = processed)
}

fun applyPitchTempo(a: PcmAudio, selStart: Int, selEnd: Int,
                    semitones: Int, tempoPercent: Int): PcmAudio {
    val hasSel = selEnd > selStart
    if (!hasSel) return pitchTempoSegment(a, 0, 0, semitones, tempoPercent)
    val start = selStart.coerceIn(0, a.frames)
    val end = selEnd.coerceIn(start, a.frames)
    val seg = pitchTempoSegment(a, start, end, semitones, tempoPercent)
    val ch = a.channels
    val tail = a.frames - end
    // Crossfade in overlap 10 ms ai giunti: niente clic, durata totale
    // ridotta dei due fade (dichiarato: max 20 ms).
    val fadeL = min(a.sampleRate / 100, min(start, seg.frames))
    val fadeR = min(a.sampleRate / 100, min(tail, seg.frames - fadeL))
        .coerceAtLeast(0)
    val outFrames = (start - fadeL) + seg.frames + (tail - fadeR)
    val out = FloatArray(outFrames * ch)
    var w = 0
    System.arraycopy(a.data, 0, out, 0, (start - fadeL) * ch)
    w += start - fadeL
    for (i in 0 until fadeL) {
        val t = (i + 1).toFloat() / (fadeL + 1)
        for (c in 0 until ch)
            out[(w + i) * ch + c] = a.data[(start - fadeL + i) * ch + c] * (1 - t) +
                seg.data[i * ch + c] * t
    }
    w += fadeL
    val segMid = seg.frames - fadeL - fadeR
    System.arraycopy(seg.data, fadeL * ch, out, w * ch, segMid * ch)
    w += segMid
    for (i in 0 until fadeR) {
        val t = (i + 1).toFloat() / (fadeR + 1)
        for (c in 0 until ch)
            out[(w + i) * ch + c] =
                seg.data[(seg.frames - fadeR + i) * ch + c] * (1 - t) +
                    a.data[(end + i) * ch + c] * t
    }
    w += fadeR
    System.arraycopy(a.data, (end + fadeR) * ch, out, w * ch,
        (tail - fadeR) * ch)
    return a.copy(data = out)
}
