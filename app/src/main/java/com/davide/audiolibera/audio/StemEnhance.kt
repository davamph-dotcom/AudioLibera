package com.davide.audiolibera.audio

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Preset "Migliora strumento" per gli stem sincronizzati di VoceLibera
 * (v1.4.4). Solo DSP classico gia' presente in AudioLibera, niente
 * modelli: declip (solo se c'e' saturazione), denoise spettrale
 * controllato (profilo dai tratti piu' quieti, riduzione max 3,5 dB,
 * saltato quando non e' sicuro), EQ leggera per tipo di stem,
 * compressore dolce senza makeup, guadagno prudente e limiter -1 dB.
 *
 * Garanzie per il round-trip: stessa durata (frame), stesso sample
 * rate, stessi canali dell'ingresso, cosi' lo stem resta sincronizzato
 * con gli altri in VoceLibera. Uno stem debole NON viene alzato in
 * modo distruttivo: guadagno massimo +3 dB e niente denoise, perche'
 * li' dentro ci sono soprattutto artefatti di separazione.
 */

data class StemEnhanceReport(
    val peakBeforeDb: Double,
    val peakAfterDb: Double,
    val rmsBeforeDb: Double,
    val rmsAfterDb: Double,
    val gainDb: Double,
    val weakStem: Boolean,
    val declippedSamples: Int,
    val denoiseApplied: Boolean,
    /** Spiegazione onesta, una riga per passo (log/UI). */
    val notes: List<String>,
)

data class StemEnhanceResult(
    val audio: PcmAudio,
    val report: StemEnhanceReport,
)

/** EQ leggera per stem: guadagni dB sulle 5 bande (60/250/1k/4k/12k). */
fun stemEqGainsDb(stemId: String?): DoubleArray = when (stemId) {
    "batteria", "drums" -> doubleArrayOf(1.0, 0.0, 0.0, 1.0, 0.5)
    "basso", "bass" -> doubleArrayOf(1.5, 0.5, -0.5, 0.0, 0.0)
    "chitarra", "guitar" -> doubleArrayOf(-1.0, 0.0, 0.5, 1.0, 0.5)
    "pianoforte", "piano" -> doubleArrayOf(0.5, 0.0, 0.0, 0.5, 0.5)
    "voce", "voce_strumenti", "voce_principale", "cori", "vocals" ->
        doubleArrayOf(-2.0, 0.0, 1.0, 1.5, 0.0)
    "base", "instrumental" -> doubleArrayOf(0.5, 0.0, 0.0, 0.5, 0.0)
    else -> doubleArrayOf(0.0, 0.0, 0.5, 0.5, 0.0)
}

/** Compressore dolce per stem: (soglia dB, rapporto, attack ms, release ms). */
fun stemCompressor(stemId: String?): DoubleArray = when (stemId) {
    "batteria", "drums" -> doubleArrayOf(-14.0, 2.0, 5.0, 120.0)
    "basso", "bass" -> doubleArrayOf(-16.0, 2.5, 10.0, 180.0)
    "voce", "voce_strumenti", "voce_principale", "cori", "vocals" ->
        doubleArrayOf(-18.0, 2.5, 10.0, 200.0)
    else -> doubleArrayOf(-18.0, 2.0, 10.0, 180.0)
}

/**
 * Stem debole: picco sotto -24 dB o RMS sotto -42 dB. Alzarlo molto
 * alzerebbe soprattutto gli artefatti di separazione: il preset lo
 * tratta con i guanti e lo dichiara.
 */
fun isWeakStem(peakDb: Double, rmsDb: Double): Boolean =
    peakDb < -24.0 || rmsDb < -42.0

/**
 * Guadagno prudente del preset: alza solo se il picco e' sotto -6 dB,
 * punta a -3 dB, tetto +6 dB (+3 dB se stem debole). Non abbassa mai:
 * il bilanciamento nel mix di VoceLibera non va stravolto, ai picchi
 * pensa il limiter finale.
 */
fun stemPrudentGainDb(peakDb: Double, weakStem: Boolean): Double {
    if (peakDb >= -6.0) return 0.0
    val cap = if (weakStem) 3.0 else 6.0
    return min(-3.0 - peakDb, cap).coerceAtLeast(0.0)
}

private fun rmsDbOf(a: PcmAudio): Double {
    if (a.data.isEmpty()) return -120.0
    var sum = 0.0
    for (v in a.data) sum += v.toDouble() * v
    return linToDb(sqrt(sum / a.data.size))
}

/**
 * Profilo di rumore dai tratti piu' quieti (decile piu' basso di
 * finestre da 0,25 s), o null quando non e' sicuro usarlo:
 * - file troppo corto (< 2 s): niente statistica affidabile;
 * - tratti quieti quasi muti (< -70 dB RMS): non c'e' rumore da togliere;
 * - tratti quieti troppo forti (> -30 dB RMS): non c'e' una pausa vera,
 *   il "profilo" sarebbe musica e il denoise la mangerebbe.
 * Ritorna (profilo, rmsTrattiQuetiDb).
 */
fun quietNoiseProfile(a: PcmAudio): Pair<FloatArray, Double>? {
    if (a.durationSec < 2.0) return null
    val mono = a.monoMix()
    val win = max(1, a.sampleRate / 4)
    val windows = ArrayList<Pair<Int, Double>>() // (inizio, rmsDb)
    var start = 0
    while (start + win <= mono.size) {
        var sum = 0.0
        for (i in start until start + win) {
            val v = mono[i].toDouble(); sum += v * v
        }
        windows.add(start to linToDb(sqrt(sum / win)))
        start += win
    }
    if (windows.size < 8) return null
    val sorted = windows.sortedBy { it.second }
    val take = max(2, windows.size / 10)
    val quiet = sorted.take(take)
    val quietRmsDb = quiet.map { it.second }.average()
    if (quietRmsDb < -70.0 || quietRmsDb > -30.0) return null
    // Concatena al massimo ~1 s di tratti quieti per il profilo.
    val maxSamples = a.sampleRate
    val buf = FloatArray(min(maxSamples, quiet.size * win))
    var written = 0
    for ((s, _) in quiet) {
        if (written >= buf.size) break
        val n = min(win, buf.size - written)
        mono.copyInto(buf, written, s, s + n)
        written += n
    }
    if (written < 2048) return null
    return noiseProfile(buf.copyOf(written)) to quietRmsDb
}

/**
 * Applica il preset "Migliora strumento" a tutto lo stem (mai alla sola
 * selezione: lo stem deve restare intero e sincronizzato).
 */
fun enhanceStem(a: PcmAudio, stemId: String?): StemEnhanceResult {
    val notes = ArrayList<String>()
    val peakBeforeDb = linToDb(peakOf(a).toDouble())
    val rmsBeforeDb = rmsDbOf(a)
    val weak = isWeakStem(peakBeforeDb, rmsBeforeDb)
    if (weak) notes.add(
        "Stem debole (picco ${"%.1f".format(peakBeforeDb)} dB, " +
            "RMS ${"%.1f".format(rmsBeforeDb)} dB): guadagno limitato a " +
            "+3 dB e niente denoise, per non alzare gli artefatti di " +
            "separazione.")

    var result = a

    // 1) Declip solo se c'e' saturazione vera.
    var declipped = 0
    if (clipPercentOf(a) > 0.001) {
        result = applyAll(result) { seg ->
            val (fixed, n) = declipChannel(seg, 0.999f, 0.7f)
            declipped += n
            fixed
        }
        notes.add("Declip: $declipped campioni saturi ricostruiti " +
            "(stima, non segnale originale).")
    }

    // 2) Denoise spettrale controllato: max 3,5 dB, sensibilità bassa.
    //    Saltato su batteria (smussa i transienti), stem deboli e
    //    quando non c'e' un tratto quieto affidabile.
    var denoiseApplied = false
    val isDrums = stemId == "batteria" || stemId == "drums"
    if (isDrums) {
        notes.add("Denoise saltato sulla batteria: smusserebbe i colpi.")
    } else if (!weak) {
        val profile = quietNoiseProfile(result)
        if (profile != null) {
            val (prof, quietDb) = profile
            result = applyAll(result) { seg ->
                spectralDenoiseChannel(seg, prof, 3.5, 0.25, -14.0)
            }
            denoiseApplied = true
            notes.add("Denoise controllato: max 3,5 dB, profilo dai " +
                "tratti quieti (RMS ${"%.0f".format(quietDb)} dB).")
        } else {
            notes.add("Denoise saltato: nessun tratto quieto affidabile " +
                "per il profilo rumore.")
        }
    }

    // 3) EQ leggera per tipo di stem (max ±2 dB).
    val eq = stemEqGainsDb(stemId)
    result = applyAll(result) { seg -> eqChannel(seg, result.sampleRate, eq) }
    notes.add("EQ leggera: " + eq.joinToString(" / ") {
        (if (it > 0) "+" else "") + "%.1f".format(it)
    } + " dB (60/250/1k/4k/12k Hz).")

    // 4) Compressore dolce, makeup 0 (al volume pensa il passo dopo).
    val comp = stemCompressor(stemId)
    result = applyAll(result) { seg ->
        compressorChannel(seg, result.sampleRate, comp[0], comp[1],
            comp[2], comp[3], 0.0)
    }
    notes.add("Compressore dolce: soglia ${"%.0f".format(comp[0])} dB, " +
        "rapporto ${"%.1f".format(comp[1])}:1, makeup 0.")

    // 5) Guadagno prudente sul picco risultante.
    val peakMidDb = linToDb(peakOf(result).toDouble())
    val gainDb = stemPrudentGainDb(peakMidDb, weak)
    if (gainDb > 0.05) {
        val g = dbToLin(gainDb).toFloat()
        result = result.copy(data = FloatArray(result.data.size) {
            result.data[it] * g
        })
        notes.add("Guadagno prudente +${"%.1f".format(gainDb)} dB " +
            "(picco verso -3 dB, tetto ${if (weak) "+3" else "+6"} dB).")
    } else {
        notes.add("Volume gia' a posto (picco " +
            "${"%.1f".format(peakMidDb)} dB): nessun guadagno, il " +
            "bilanciamento nel mix resta quello di VoceLibera.")
    }

    // 6) Limiter finale -1 dB: niente picchi oltre, mai.
    result = applyAll(result) { seg ->
        limiterChannel(seg, result.sampleRate, -1.0)
    }
    notes.add("Limiter finale -1 dB. Durata, sample rate e canali " +
        "invariati: lo stem resta sincronizzato.")
    notes.add("Avviso: uno stem separato puo' contenere artefatti " +
        "(residui degli altri strumenti, effetto acquario). Il preset " +
        "li rende meno evidenti, non li elimina: confronta Prima/Dopo.")

    // Garanzia round-trip: lunghezza identica (i passi sopra la
    // conservano gia'; controllo esplicito per non fidarsi).
    check(result.frames == a.frames && result.sampleRate == a.sampleRate &&
        result.channels == a.channels) {
        "Preset stem: durata/sample rate cambiati (${a.frames}->" +
            "${result.frames} frame), annullo"
    }
    val peakAfterDb = linToDb(peakOf(result).toDouble())
    check(peakAfterDb <= -0.99) { "Preset stem: picco finale " +
        "$peakAfterDb dB oltre il limiter -1 dB, annullo" }
    return StemEnhanceResult(
        audio = result,
        report = StemEnhanceReport(
            peakBeforeDb = peakBeforeDb,
            peakAfterDb = peakAfterDb,
            rmsBeforeDb = rmsBeforeDb,
            rmsAfterDb = rmsDbOf(result),
            gainDb = gainDb,
            weakStem = weak,
            declippedSamples = declipped,
            denoiseApplied = denoiseApplied,
            notes = notes,
        ),
    )
}
