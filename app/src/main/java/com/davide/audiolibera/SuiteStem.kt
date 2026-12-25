package com.davide.audiolibera

/**
 * Contratto suite per il round-trip degli stem VoceLibera (v1.4.4).
 *
 * VoceLibera (Strumenti personale) invia uno stem ad AudioLibera con
 * ACTION_SEND esplicito, mime audio/wav, EXTRA_STREAM da FileProvider e
 * gli extra qui sotto. AudioLibera lo modifica e lo rimanda con lo
 * stesso contratto (ORIGIN=AudioLibera), cosi' VoceLibera puo'
 * reinserirlo nel progetto giusto, sincronizzato con gli altri stem.
 *
 * Questo file e' logica pura (niente Android): costanti, normalizzazione
 * e etichette sono testabili su JVM.
 */
object SuiteContract {
    const val EXTRA_ORIGIN = "com.davide.suite.ORIGIN"
    const val EXTRA_TITLE = "com.davide.suite.TITLE"
    const val EXTRA_ARTIST = "com.davide.suite.ARTIST"
    const val EXTRA_ALBUM = "com.davide.suite.ALBUM"
    const val EXTRA_YEAR = "com.davide.suite.YEAR"
    const val EXTRA_TRACK = "com.davide.suite.TRACK"
    const val EXTRA_GENRE = "com.davide.suite.GENRE"
    const val EXTRA_COVER_URI = "com.davide.suite.COVER_URI"
    const val EXTRA_STEM_ID = "com.davide.suite.STEM_ID"
    const val EXTRA_STEM_LABEL = "com.davide.suite.STEM_LABEL"
    const val EXTRA_PROJECT_TOKEN = "com.davide.suite.PROJECT_TOKEN"
    const val EXTRA_RETURN_PACKAGE = "com.davide.suite.RETURN_PACKAGE"
    /** Gia' usato dal ponte karaoke verso VideoLibera. */
    const val EXTRA_DURATION_MS = "com.davide.suite.DURATION_MS"

    const val PACKAGE_VOCELIBERA = "com.davide.vocelibera"
    const val ORIGIN_VOCELIBERA = "VoceLibera"
    const val ORIGIN_AUDIOLIBERA = "AudioLibera"
}

/** Metadati brano che viaggiano con lo stem e tornano indietro intatti. */
data class SuiteMeta(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: String? = null,
    val track: String? = null,
    val genre: String? = null,
    /** URI copertina come stringa (il mittente puo' mandare Uri o String). */
    val coverUri: String? = null,
) {
    /** Riga leggibile "Artista · Album · Anno · Traccia · Genere". */
    fun summaryLine(): String? {
        val parts = listOfNotNull(
            artist?.ifBlank { null },
            album?.ifBlank { null },
            year?.ifBlank { null },
            track?.ifBlank { null }?.let { "traccia $it" },
            genre?.ifBlank { null },
        )
        return parts.joinToString(" · ").ifBlank { null }
    }
}

/**
 * Stem sincronizzato ricevuto da VoceLibera. [stemId] e' l'identificativo
 * stabile (batteria/basso/altro/chitarra/pianoforte/voce_strumenti/base/
 * voce/cori/...), [projectToken] il nome della cartella progetto in
 * VoceLibera: insieme dicono dove lo stem rimandato deve rientrare.
 */
data class StemHandoff(
    val stemId: String,
    val stemLabel: String,
    val projectToken: String?,
    val returnPackage: String,
    val meta: SuiteMeta = SuiteMeta(),
)

/** Normalizza uno STEM_ID grezzo: minuscolo, spazi/trattini -> underscore. */
fun normalizeStemId(raw: String?): String? {
    val id = raw?.trim()?.lowercase()
        ?.replace(Regex("[\\s-]+"), "_")
        ?.replace(Regex("[^a-z0-9_]"), "")
        ?.trim('_')
    return id?.ifBlank { null }
}

/** Etichetta italiana per gli stem noti; [provided] (STEM_LABEL) vince. */
fun stemLabelFor(stemId: String, provided: String?): String {
    provided?.trim()?.ifBlank { null }?.let { return it }
    return when (stemId) {
        "batteria", "drums" -> "Batteria"
        "basso", "bass" -> "Basso"
        "altro", "other" -> "Altro"
        "chitarra", "guitar" -> "Chitarra"
        "pianoforte", "piano" -> "Pianoforte"
        "voce_strumenti" -> "Voce (Strumenti)"
        "voce_principale" -> "Voce principale"
        "voce", "vocals" -> "Voce"
        "cori", "choir", "backing_vocals" -> "Cori"
        "base", "instrumental", "accompaniment" -> "Base"
        else -> stemId.replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }
}

/**
 * Costruisce lo [StemHandoff] dagli extra grezzi, o null se non c'e' uno
 * STEM_ID valido (condivisione normale, non uno stem sincronizzato).
 * Il pacchetto di ritorno e' onorato solo se e' VoceLibera: un extra
 * arbitrario non deve poter dirottare il WAV modificato altrove.
 */
fun stemHandoffFrom(
    stemIdRaw: String?,
    stemLabelRaw: String?,
    projectTokenRaw: String?,
    returnPackageRaw: String?,
    meta: SuiteMeta,
): StemHandoff? {
    val stemId = normalizeStemId(stemIdRaw) ?: return null
    val returnPackage = returnPackageRaw?.trim()
        ?.takeIf { it == SuiteContract.PACKAGE_VOCELIBERA }
        ?: SuiteContract.PACKAGE_VOCELIBERA
    return StemHandoff(
        stemId = stemId,
        stemLabel = stemLabelFor(stemId, stemLabelRaw),
        projectToken = projectTokenRaw?.trim()?.ifBlank { null },
        returnPackage = returnPackage,
        meta = meta,
    )
}

/** Nome file sicuro per il WAV rimandato: "<progetto>_<stem>.wav". */
fun stemReturnFileName(stem: StemHandoff): String {
    val base = listOfNotNull(stem.projectToken, stem.stemId)
        .joinToString("_")
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .trim('_', '.')
        .ifBlank { stem.stemId }
    return "$base.wav"
}
