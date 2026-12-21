package com.davide.audiolibera.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Accompagnamento DSP originale (Fase 4, v1.4.0) — NON è IA.
 *
 * Ricerca modelli IA locali (2026-12-18, fonti primarie nel report):
 * MusicGen/JASCO pesi CC BY-NC 4.0 (JASCO sarebbe il più adatto: accordi
 * come condizione, ma clip 10 s, 400M-1B, non commerciale); Stable Audio
 * Open pesi sotto Stability Community License, gated, max 47 s da testo;
 * ACE-Step/YuE licenze permissive ma multi-GB, runtime GPU/PyTorch, nessun
 * export ONNX Android validato e generazione di brani interi non allineati
 * campione-per-campione alla base esistente. Nessun modello era quindi
 * validabile onestamente in questa fase sul telefono: qui c'è DSP classico
 * dichiarato, offline, senza pesi scaricati e senza etichetta IA.
 *
 * Catena: cromagramma FFT (4096, hop 2048) -> template triadi maggiori/
 * minori (24 accordi) con enfasi sul basso per la fondamentale ->
 * smoothing Viterbi-lite (penalità di cambio) -> segmenti accordo con
 * confidenza -> tonalità con profili Krumhansl-Kessler -> sintesi
 * wavetable originale (basso, piano ad armoniche smorzate, archi/pad
 * detunati) con pattern ritmici semplici e humanize leggero deterministico.
 *
 * Limiti onesti: solo triadi maggiori/minori (niente settime/diminuiti/
 * modulazioni fini), metrica assunta 4/4, fase del beat ancorata all'inizio
 * di ogni segmento accordo, timbri sintetizzati semplici (non campioni
 * reali). Accordi e tonalità sono correggibili in UI.
 */

val NOTE_NAMES_IT = listOf("Do", "Do#", "Re", "Re#", "Mi", "Fa",
    "Fa#", "Sol", "Sol#", "La", "La#", "Si")

data class ChordSegment(
    val startSec: Double,
    val endSec: Double,
    val rootPc: Int,          // 0=Do .. 11=Si
    val minor: Boolean,
    val confidence: Int,      // 0..100
) {
    val name: String get() = NOTE_NAMES_IT[rootPc] + if (minor) " minore" else " maggiore"
    val shortName: String get() = NOTE_NAMES_IT[rootPc] + if (minor) "m" else ""
}

data class HarmonyAnalysis(
    val segments: List<ChordSegment>,
    val keyRootPc: Int,
    val keyMinor: Boolean,
    val keyConfidence: Int,   // 0..100
    val bpm: Double,          // 0 = non stimato
    val meanConfidence: Int,
) {
    val keyName: String get() =
        NOTE_NAMES_IT[keyRootPc] + if (keyMinor) " minore" else " maggiore"
}

data class AccompSettings(
    val style: Int = 0,               // 0 Ballata, 1 Pop, 2 Morbido
    val bpm: Double = 100.0,
    val bassGain: Float = 0.55f,
    val pianoGain: Float = 0.45f,
    val stringsGain: Float = 0.40f,
    val originalGain: Float = 1.0f,
    val bassOn: Boolean = true,
    val pianoOn: Boolean = true,
    val stringsOn: Boolean = true,
    val transposeSemitones: Int = 0,  // traspone solo gli strumenti aggiunti
)

// ---------- Cromagramma ----------

private class ChromaFrames(
    val chroma: Array<DoubleArray>,   // per frame, 12 classi normalizzate
    val bass: Array<DoubleArray>,     // idem, solo frequenze basse
    val energy: DoubleArray,
    val hopSec: Double,
)

private fun chromaFrames(a: PcmAudio): ChromaFrames {
    val sr = a.sampleRate
    val fftSize = 4096
    val hop = 2048
    val frames = max(1, (a.frames - fftSize) / hop + 1)
    val chroma = Array(frames) { DoubleArray(12) }
    val bass = Array(frames) { DoubleArray(12) }
    val energy = DoubleArray(frames)
    val re = DoubleArray(fftSize); val im = DoubleArray(fftSize)
    for (f in 0 until frames) {
        val start = f * hop
        var e = 0.0
        for (i in 0 until fftSize) {
            val idx = start + i
            var v = 0.0
            if (idx < a.frames) {
                for (c in 0 until a.channels) v += a.data[idx * a.channels + c]
                v /= a.channels
            }
            e += v * v
            val w = 0.5 - 0.5 * cos(2 * PI * i / (fftSize - 1))
            re[i] = v * w; im[i] = 0.0
        }
        energy[f] = sqrt(e / fftSize)
        fft(re, im, false)
        for (bin in 1 until fftSize / 2) {
            val freq = bin.toDouble() * sr / fftSize
            if (freq < 50.0 || freq > 5000.0) continue
            val mag = sqrt(re[bin] * re[bin] + im[bin] * im[bin])
            if (mag <= 0) continue
            // Peso log-magnitudine: riduce il dominio delle armoniche forti.
            val w = ln(1.0 + mag)
            val midi = 69.0 + 12.0 * (ln(freq / 440.0) / ln(2.0))
            val pc = ((midi.roundToInt() % 12) + 12) % 12
            // Le armoniche superiori (5a, 3a maggiore) inquinano il croma:
            // peso calante con la frequenza.
            val roll = 1.0 / (1.0 + freq / 1200.0)
            chroma[f][pc] += w * roll
            if (freq < 300.0) bass[f][pc] += w
        }
        normalize12(chroma[f]); normalize12(bass[f])
    }
    return ChromaFrames(chroma, bass, energy, hop.toDouble() / sr)
}

private fun normalize12(v: DoubleArray) {
    var s = 0.0; for (x in v) s += x
    if (s > 1e-9) for (i in v.indices) v[i] /= s
}

// Template triade: fondamentale, terza, quinta (+ penalità implicita coseno).
private fun chordTemplate(root: Int, minor: Boolean): DoubleArray {
    val t = DoubleArray(12)
    t[root] = 1.0
    t[(root + if (minor) 3 else 4) % 12] = 0.85
    t[(root + 7) % 12] = 0.75
    return t
}

private fun cosine(a: DoubleArray, b: DoubleArray): Double {
    var dot = 0.0; var na = 0.0; var nb = 0.0
    for (i in 0 until 12) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
    return if (na > 1e-12 && nb > 1e-12) dot / sqrt(na * nb) else 0.0
}

/** Analisi armonica completa: accordi segmentati, tonalità, BPM stimato. */
fun analyzeHarmony(a: PcmAudio): HarmonyAnalysis {
    val cf = chromaFrames(a)
    val n = cf.chroma.size
    // Smoothing temporale del croma (~0,5 s) prima del matching.
    val smoothWin = max(1, (0.5 / cf.hopSec).roundToInt())
    val sm = Array(n) { DoubleArray(12) }
    val smBass = Array(n) { DoubleArray(12) }
    for (f in 0 until n) {
        val lo = max(0, f - smoothWin / 2); val hi = min(n - 1, f + smoothWin / 2)
        for (g in lo..hi) for (pc in 0 until 12) {
            sm[f][pc] += cf.chroma[g][pc]; smBass[f][pc] += cf.bass[g][pc]
        }
        normalize12(sm[f]); normalize12(smBass[f])
    }
    // Punteggi 24 accordi per frame.
    val templates = Array(24) { chordTemplate(it % 12, it >= 12) }
    val scores = Array(n) { f ->
        DoubleArray(24) { c ->
            cosine(sm[f], templates[c]) + 0.30 * smBass[f][c % 12]
        }
    }
    // Viterbi-lite: penalità di cambio accordo, niente cambi nervosi.
    val changePenalty = 0.18
    val dp = Array(n) { DoubleArray(24) }
    val back = Array(n) { IntArray(24) }
    for (c in 0 until 24) dp[0][c] = scores[0][c]
    for (f in 1 until n) {
        for (c in 0 until 24) {
            var best = Double.NEGATIVE_INFINITY; var bestPrev = c
            for (p in 0 until 24) {
                val v = dp[f - 1][p] - if (p == c) 0.0 else changePenalty
                if (v > best) { best = v; bestPrev = p }
            }
            dp[f][c] = best + scores[f][c]; back[f][c] = bestPrev
        }
    }
    val path = IntArray(n)
    var last = 0; for (c in 1 until 24) if (dp[n - 1][c] > dp[n - 1][last]) last = c
    for (f in n - 1 downTo 0) { path[f] = last; last = back[f][last] }
    // Segmenti: unisci frame consecutivi, assorbi segmenti < 0,6 s nel vicino.
    data class Raw(var start: Int, var end: Int, var chord: Int)
    val raw = mutableListOf<Raw>()
    for (f in 0 until n) {
        if (raw.isEmpty() || raw.last().chord != path[f]) raw.add(Raw(f, f + 1, path[f]))
        else raw.last().end = f + 1
    }
    var merged = true
    while (merged && raw.size > 1) {
        merged = false
        val minFrames = max(1, (0.6 / cf.hopSec).roundToInt())
        val idx = raw.indexOfFirst { it.end - it.start < minFrames }
        if (idx >= 0) {
            val seg = raw[idx]
            val prev = raw.getOrNull(idx - 1); val next = raw.getOrNull(idx + 1)
            when {
                prev != null && (next == null ||
                    prev.end - prev.start >= next.end - next.start) -> {
                    prev.end = seg.end; raw.removeAt(idx)
                }
                next != null -> { next.start = seg.start; raw.removeAt(idx) }
            }
            // Riunisci eventuali vicini diventati uguali.
            var i = 0
            while (i < raw.size - 1) {
                if (raw[i].chord == raw[i + 1].chord) {
                    raw[i].end = raw[i + 1].end; raw.removeAt(i + 1)
                } else i++
            }
            merged = true
        }
    }
    val segments = raw.map { seg ->
        var bestSum = 0.0; var marginSum = 0.0; var count = 0
        for (f in seg.start until seg.end) {
            val s = scores[f]
            var second = 0.0
            for (c in 0 until 24) if (c != seg.chord && s[c] > second) second = s[c]
            bestSum += s[seg.chord]; marginSum += s[seg.chord] - second; count++
        }
        val mean = if (count > 0) bestSum / count else 0.0
        val margin = if (count > 0) marginSum / count else 0.0
        // Confidenza onesta: punteggio assoluto + margine sul secondo.
        val conf = ((mean - 0.45) * 90 + margin * 160).roundToInt().coerceIn(5, 97)
        ChordSegment(
            startSec = seg.start * cf.hopSec,
            endSec = min(a.durationSec, seg.end * cf.hopSec),
            rootPc = seg.chord % 12, minor = seg.chord >= 12,
            confidence = conf,
        )
    }
    // Tonalità: profili Krumhansl-Kessler sul croma globale pesato energia.
    val global = DoubleArray(12)
    for (f in 0 until n) {
        val w = 0.2 + cf.energy[f]
        for (pc in 0 until 12) global[pc] += sm[f][pc] * w
    }
    normalize12(global)
    val majorProfile = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09,
        2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    val minorProfile = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53,
        2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
    var bestKey = 0; var bestKeyMinor = false
    var bestCorr = Double.NEGATIVE_INFINITY; var secondCorr = Double.NEGATIVE_INFINITY
    for (root in 0 until 12) for (minor in listOf(false, true)) {
        val prof = if (minor) minorProfile else majorProfile
        val rotated = DoubleArray(12) { prof[(it - root + 12) % 12] }
        val corr = pearson(global, rotated)
        if (corr > bestCorr) {
            secondCorr = bestCorr; bestCorr = corr; bestKey = root; bestKeyMinor = minor
        } else if (corr > secondCorr) secondCorr = corr
    }
    val keyConf = ((bestCorr - 0.3) * 70 + (bestCorr - secondCorr) * 120)
        .roundToInt().coerceIn(5, 97)
    val meanConf = if (segments.isEmpty()) 0
        else segments.sumOf { it.confidence } / segments.size
    return HarmonyAnalysis(segments, bestKey, bestKeyMinor, keyConf,
        estimateBpmFromEnergy(cf), meanConf)
}

private fun pearson(a: DoubleArray, b: DoubleArray): Double {
    val ma = a.average(); val mb = b.average()
    var num = 0.0; var da = 0.0; var db = 0.0
    for (i in a.indices) {
        num += (a[i] - ma) * (b[i] - mb)
        da += (a[i] - ma).pow(2); db += (b[i] - mb).pow(2)
    }
    return if (da > 1e-12 && db > 1e-12) num / sqrt(da * db) else 0.0
}

/** BPM da autocorrelazione dell'onset (energia+flusso croma). 0 se incerto. */
private fun estimateBpmFromEnergy(cf: ChromaFrames): Double {
    val n = cf.energy.size
    if (n < 40) return 0.0
    val onset = DoubleArray(n)
    for (f in 1 until n) {
        var flux = 0.0
        for (pc in 0 until 12) {
            val d = cf.chroma[f][pc] - cf.chroma[f - 1][pc]
            if (d > 0) flux += d
        }
        onset[f] = max(0.0, cf.energy[f] - cf.energy[f - 1]) * 2 + flux * 0.15
    }
    val mean = onset.average()
    for (i in onset.indices) onset[i] -= mean
    var bestLag = 0; var bestVal = 0.0
    val minLag = max(2, (60.0 / 180 / cf.hopSec).roundToInt())
    val maxLag = min(n / 2, (60.0 / 45 / cf.hopSec).roundToInt())
    for (lag in minLag..maxLag) {
        var s = 0.0
        for (i in 0 until n - lag) s += onset[i] * onset[i + lag]
        s /= (n - lag)
        // Leggera preferenza per 70-140 BPM (ottave ambigue dichiarate in UI).
        val bpm = 60.0 / (lag * cf.hopSec)
        val pref = if (bpm in 70.0..140.0) 1.15 else 1.0
        if (s * pref > bestVal) { bestVal = s * pref; bestLag = lag }
    }
    if (bestLag == 0 || bestVal <= 0) return 0.0
    // Interpolazione parabolica sul picco.
    fun ac(lag: Int): Double {
        if (lag < 1 || lag >= n) return 0.0
        var s = 0.0; for (i in 0 until n - lag) s += onset[i] * onset[i + lag]
        return s / (n - lag)
    }
    val y0 = ac(bestLag - 1); val y1 = ac(bestLag); val y2 = ac(bestLag + 1)
    val denom = y0 - 2 * y1 + y2
    val shift = if (abs(denom) > 1e-12) 0.5 * (y0 - y2) / denom else 0.0
    return 60.0 / ((bestLag + shift.coerceIn(-0.5, 0.5)) * cf.hopSec)
}

// ---------- Sintesi wavetable originale ----------

private const val TABLE_SIZE = 2048

private fun makeTable(harmonics: DoubleArray): FloatArray {
    val t = FloatArray(TABLE_SIZE)
    var peak = 0.0
    for (i in 0 until TABLE_SIZE) {
        var v = 0.0
        for (h in harmonics.indices) {
            if (harmonics[h] != 0.0)
                v += harmonics[h] * sin(2 * PI * (h + 1) * i / TABLE_SIZE)
        }
        t[i] = v.toFloat(); peak = max(peak, abs(v))
    }
    if (peak > 0) for (i in t.indices) t[i] = (t[i] / peak).toFloat()
    return t
}

// Basso: fondamentale piena + armoniche calanti. Piano: armoniche smorzate
// (inviluppo esponenziale in rendering). Archi: dente di sega addolcito.
private val BASS_TABLE by lazy { makeTable(doubleArrayOf(1.0, 0.45, 0.22, 0.10, 0.04)) }
private val PIANO_TABLE by lazy {
    makeTable(doubleArrayOf(1.0, 0.55, 0.32, 0.18, 0.10, 0.05, 0.025))
}
private val STRINGS_TABLE by lazy {
    makeTable(DoubleArray(10) { 1.0 / (it + 1) })
}

private fun midiFreq(midi: Double): Double = 440.0 * 2.0.pow((midi - 69.0) / 12.0)

private class NoteEvent(
    val startSec: Double, val durSec: Double, val midi: Double,
    val velocity: Double, val pan: Double, // -1..1
)

/**
 * Rende il mix: originale * originalGain + strumenti sintetizzati sui
 * segmenti accordo. Stessa durata/canali dell'originale (allineato).
 * soloInstruments=true azzera l'originale (per export traccia strumenti).
 */
fun renderAccompaniment(a: PcmAudio, segments: List<ChordSegment>,
                        s: AccompSettings,
                        soloInstruments: Boolean = false): PcmAudio {
    val sr = a.sampleRate
    val out = FloatArray(a.data.size)
    val origGain = if (soloInstruments) 0f else s.originalGain
    for (i in out.indices) out[i] = a.data[i] * origGain
    if (segments.isEmpty()) return a.copy(data = out)
    val beat = 60.0 / s.bpm.coerceIn(40.0, 200.0)
    val rnd = Random(20261218)
    val bassNotes = mutableListOf<NoteEvent>()
    val pianoNotes = mutableListOf<NoteEvent>()
    val stringNotes = mutableListOf<NoteEvent>()
    fun human(): Double = (rnd.nextDouble() - 0.5) * 0.016 // ±8 ms
    fun vel(base: Double): Double = base * (0.92 + rnd.nextDouble() * 0.16)

    for (seg in segments) {
        val root = ((seg.rootPc + s.transposeSemitones) % 12 + 12) % 12
        val third = if (seg.minor) 3 else 4
        val segDur = max(0.1, seg.endSec - seg.startSec)
        val bassRoot = 36 + root + if (root > 7) -12 else 0   // Do2..Sol2 circa
        val chordMidis = listOf(57 + root, 57 + root + third, 57 + root + 7)
            .map { if (it > 72) it - 12 else it }
        // --- Basso ---
        if (s.bassOn) when (s.style) {
            1 -> { // Pop: ottavi radice/radice/ottava/quinta
                var t = seg.startSec; var step = 0
                val pattern = listOf(0, 0, 12, 0, 7, 0, 12, 7)
                while (t < seg.endSec - 0.05) {
                    bassNotes += NoteEvent(t + human(), min(beat / 2, seg.endSec - t),
                        (bassRoot + pattern[step % pattern.size]).toDouble(),
                        vel(0.9), 0.0)
                    t += beat / 2; step++
                }
            }
            2 -> bassNotes += NoteEvent(seg.startSec, segDur,
                bassRoot.toDouble(), 0.85, 0.0) // Morbido: nota lunga
            else -> { // Ballata: radice sul 1, quinta sul 3 (4/4 assunto)
                var t = seg.startSec; var bar = 0
                while (t < seg.endSec - 0.05) {
                    val off = if (bar % 2 == 0) 0 else 7
                    bassNotes += NoteEvent(t + human(),
                        min(beat * 2, seg.endSec - t),
                        (bassRoot + off).toDouble(), vel(0.9), 0.0)
                    t += beat * 2; bar++
                }
            }
        }
        // --- Piano (arpeggio) ---
        if (s.pianoOn && s.style != 2) {
            val stepDur = if (s.style == 1) beat / 2 else beat
            val arp = listOf(0, 1, 2, 1)
            var t = seg.startSec; var step = 0
            while (t < seg.endSec - 0.05) {
                val midi = chordMidis[arp[step % arp.size]] + 12
                pianoNotes += NoteEvent(t + human(), stepDur * 1.8,
                    midi.toDouble(), vel(if (step % 4 == 0) 0.85 else 0.65), -0.15)
                t += stepDur; step++
            }
        } else if (s.pianoOn) { // Morbido: accordo piano a inizio segmento
            for (m in chordMidis) pianoNotes += NoteEvent(
                seg.startSec + human(), min(segDur, beat * 4),
                (m + 12).toDouble(), vel(0.5), -0.1)
        }
        // --- Archi/pad: accordo sostenuto con attacco dolce ---
        if (s.stringsOn) {
            for ((i, m) in chordMidis.withIndex()) {
                stringNotes += NoteEvent(seg.startSec, segDur,
                    m.toDouble(), 0.55, (i - 1) * 0.35)
            }
        }
    }
    renderNotes(out, a.channels, sr, bassNotes, BASS_TABLE,
        s.bassGain * 0.38f, attackSec = 0.008, releaseSec = 0.06,
        decayTauSec = 0.0)
    renderNotes(out, a.channels, sr, pianoNotes, PIANO_TABLE,
        s.pianoGain * 0.26f, attackSec = 0.004, releaseSec = 0.08,
        decayTauSec = 0.55)
    renderNotes(out, a.channels, sr, stringNotes, STRINGS_TABLE,
        s.stringsGain * 0.15f, attackSec = 0.35, releaseSec = 0.35,
        decayTauSec = 0.0, detuneCents = 5.0)
    // Headroom automatico dichiarato in UI: se il mix supera 0,98 tutto
    // viene abbassato proporzionalmente (mai clipping, mai solo una parte).
    var peak = 0f; for (v in out) peak = max(peak, abs(v))
    if (peak > 0.98f) {
        val g = 0.98f / peak
        for (i in out.indices) out[i] *= g
    }
    return a.copy(
        name = a.name + if (soloInstruments) " (solo strumenti DSP)"
               else " (+ strumenti DSP)",
        data = out)
}

private fun renderNotes(out: FloatArray, channels: Int, sr: Int,
                        notes: List<NoteEvent>, table: FloatArray,
                        gain: Float, attackSec: Double, releaseSec: Double,
                        decayTauSec: Double, detuneCents: Double = 0.0) {
    if (gain <= 0f || notes.isEmpty()) return
    val frames = out.size / channels
    for (note in notes) {
        val startFrame = (note.startSec * sr).roundToInt().coerceIn(0, frames)
        val durFrames = (note.durSec * sr).roundToInt()
        val endFrame = min(frames, startFrame + durFrames)
        if (endFrame <= startFrame) continue
        val freq = midiFreq(note.midi)
        val panL = cos((note.pan + 1) * PI / 4)
        val panR = sin((note.pan + 1) * PI / 4)
        // Due oscillatori detunati per gli archi (chorus naturale), uno altrove.
        val detunes = if (detuneCents > 0)
            doubleArrayOf(-detuneCents, detuneCents) else doubleArrayOf(0.0)
        for (det in detunes) {
            val f = freq * 2.0.pow(det / 1200.0)
            var phase = 0.0
            val phaseInc = f * TABLE_SIZE / sr
            val amp = gain * note.velocity / detunes.size
            for (frame in startFrame until endFrame) {
                val tSec = (frame - startFrame).toDouble() / sr
                val remain = (endFrame - frame).toDouble() / sr
                var env = 1.0
                if (tSec < attackSec) env *= tSec / attackSec
                if (remain < releaseSec) env *= remain / releaseSec
                if (decayTauSec > 0) env *= exp(-tSec / decayTauSec)
                val idx = phase.toInt() % TABLE_SIZE
                val frac = phase - phase.toInt()
                val v0 = table[idx]; val v1 = table[(idx + 1) % TABLE_SIZE]
                val sample = (v0 + (v1 - v0) * frac) * amp * env
                if (channels == 1) {
                    out[frame] += sample.toFloat()
                } else {
                    out[frame * channels] += (sample * panL * 1.414).toFloat()
                    out[frame * channels + 1] += (sample * panR * 1.414).toFloat()
                    for (c in 2 until channels)
                        out[frame * channels + c] += sample.toFloat()
                }
                phase += phaseInc
                if (phase >= TABLE_SIZE * 1024) phase %= TABLE_SIZE
            }
        }
    }
}
