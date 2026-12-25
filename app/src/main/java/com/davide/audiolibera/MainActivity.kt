package com.davide.audiolibera

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import com.davide.audiolibera.ui.AudioLiberaApp

data class IncomingShare(
    val uris: List<Uri>,
    val origin: String?,
    val title: String?,
    val stamp: Long = System.nanoTime(),
    /** Stem sincronizzato VoceLibera (v1.4.4), null per condivisioni normali. */
    val stem: StemHandoff? = null,
)

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<IncomingShare?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming.value = extract(intent)
        setContent { AudioLiberaApp(incoming.value) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extract(intent)?.let { incoming.value = it }
    }

    /**
     * Extra suite come stringa, tollerante al tipo: YEAR/TRACK possono
     * arrivare come Int, COVER_URI come Uri o String a seconda del
     * mittente. Restituisce null se assente o vuoto.
     */
    private fun extraString(intent: Intent, key: String): String? {
        val v = runCatching { intent.extras?.get(key) }.getOrNull()
            ?: return null
        return v.toString().trim().ifBlank { null }
    }

    private fun extract(intent: Intent?): IncomingShare? {
        if (intent == null) return null
        val uris = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            Intent.ACTION_SEND_MULTIPLE ->
                @Suppress("DEPRECATION")
                (intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                    ?: emptyList())
            else -> emptyList()
        }
        if (uris.isEmpty()) return null
        val title = extraString(intent, SuiteContract.EXTRA_TITLE)
            ?: intent.getStringExtra(Intent.EXTRA_TITLE)
            ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val meta = SuiteMeta(
            title = title,
            artist = extraString(intent, SuiteContract.EXTRA_ARTIST),
            album = extraString(intent, SuiteContract.EXTRA_ALBUM),
            year = extraString(intent, SuiteContract.EXTRA_YEAR),
            track = extraString(intent, SuiteContract.EXTRA_TRACK),
            genre = extraString(intent, SuiteContract.EXTRA_GENRE),
            coverUri = extraString(intent, SuiteContract.EXTRA_COVER_URI),
        )
        val stem = stemHandoffFrom(
            stemIdRaw = extraString(intent, SuiteContract.EXTRA_STEM_ID),
            stemLabelRaw = extraString(intent, SuiteContract.EXTRA_STEM_LABEL),
            projectTokenRaw =
                extraString(intent, SuiteContract.EXTRA_PROJECT_TOKEN),
            returnPackageRaw =
                extraString(intent, SuiteContract.EXTRA_RETURN_PACKAGE),
            meta = meta,
        )
        if (stem != null) {
            AppState.addLog(
                "Stem VoceLibera ricevuto: id=${stem.stemId} " +
                    "etichetta=${stem.stemLabel} " +
                    "progetto=${stem.projectToken ?: "(nessun token)"} " +
                    "ritorno=${stem.returnPackage} " +
                    "titolo=${meta.title ?: "-"} " +
                    "meta=${meta.summaryLine() ?: "-"} " +
                    "copertina=${if (meta.coverUri != null) "sì" else "no"}")
        }
        return IncomingShare(
            uris = uris,
            origin = extraString(intent, SuiteContract.EXTRA_ORIGIN),
            title = title,
            stem = stem,
        )
    }
}
