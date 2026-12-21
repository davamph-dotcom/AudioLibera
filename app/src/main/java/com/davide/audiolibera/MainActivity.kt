package com.davide.audiolibera

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import com.davide.audiolibera.ui.AudioLiberaApp

/** Contratto suite: extra standard per origine e titolo. */
object SuiteContract {
    const val EXTRA_ORIGIN = "com.davide.suite.ORIGIN"
    const val EXTRA_TITLE = "com.davide.suite.TITLE"
}

data class IncomingShare(
    val uris: List<Uri>,
    val origin: String?,
    val title: String?,
    val stamp: Long = System.nanoTime(),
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
        return IncomingShare(
            uris = uris,
            origin = intent.getStringExtra(SuiteContract.EXTRA_ORIGIN),
            title = intent.getStringExtra(SuiteContract.EXTRA_TITLE)
                ?: intent.getStringExtra(Intent.EXTRA_TITLE)
                ?: intent.getStringExtra(Intent.EXTRA_SUBJECT),
        )
    }
}
