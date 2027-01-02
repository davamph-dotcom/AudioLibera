package com.davide.audiolibera.ui

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.davide.audiolibera.AppState
import com.davide.audiolibera.audio.AlignAnalysis
import com.davide.audiolibera.audio.MixSettings
import com.davide.audiolibera.audio.PcmAudio
import com.davide.audiolibera.audio.PlaybackHub
import com.davide.audiolibera.audio.analyzeAlignment
import com.davide.audiolibera.audio.decodeAudio
import com.davide.audiolibera.audio.fmtTime
import com.davide.audiolibera.audio.renderMix
import com.davide.audiolibera.audio.writeFlac
import com.davide.audiolibera.audio.writeMp3
import com.davide.audiolibera.audio.writeWav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
private fun AlignCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().suiteExpand(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

private fun peaksOf(a: PcmAudio, cols: Int = 360): FloatArray {
    val out = FloatArray(cols)
    val per = max(1, a.frames / cols)
    for (c in 0 until cols) {
        var p = 0f
        val start = c * per
        val end = min(a.frames, start + per)
        val step = max(1, (end - start) / 400)
        var f = start
        while (f < end) {
            for (ch in 0 until a.channels)
                p = max(p, abs(a.data[f * a.channels + ch]))
            f += step
        }
        out[c] = p
    }
    return out
}

/** Waveform compatta opaca di una traccia, con spostamento in secondi. */
@Composable
private fun TrackWave(label: String, a: PcmAudio, shiftSec: Double,
                      viewSec: Double, color: Color,
                      onDragSec: ((Double) -> Unit)? = null) {
    val peaks = remember(a) { peaksOf(a) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$label · ${a.name} · ${fmtTime(a.durationSec)}",
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            maxLines = 2)
        Box(Modifier.fillMaxWidth().height(72.dp)
            .clip(RoundedCornerShape(10.dp)).background(Color(0xFF0A0E18))
            .then(if (onDragSec != null) Modifier.pointerInput(viewSec) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    onDragSec(dragAmount / size.width * viewSec)
                }
            } else Modifier)) {
            Canvas(Modifier.fillMaxWidth().height(72.dp)) {
                val midY = size.height / 2
                drawLine(Color(0xFF33415E), Offset(0f, midY),
                    Offset(size.width, midY), strokeWidth = 1f)
                val colW = size.width / peaks.size
                for (c in peaks.indices) {
                    val t = c.toDouble() / peaks.size * a.durationSec + shiftSec
                    val x = (t / viewSec * size.width).toFloat()
                    if (x < 0 || x > size.width) continue
                    val h = max(1f, peaks[c] * size.height * 0.46f)
                    drawLine(color, Offset(x, midY - h), Offset(x, midY + h),
                        strokeWidth = max(1f, colW * 0.8f))
                }
            }
        }
    }
}

private data class AlignState(
    val offsetSec: Double = 0.0,
    val voiceGainDb: Float = 0f,
    val baseGainDb: Float = -3f,
    val voiceMuted: Boolean = false,
    val baseMuted: Boolean = false,
    val soloVoice: Boolean = false,
    val soloBase: Boolean = false,
    val stretchPercent: Float = 0f,
    val reverbMix: Float = 0f,
    val includeIntro: Boolean = true,
    val sectionDeltas: List<Pair<Double, Double>> = emptyList(),
)

private fun saveAlignProject(ctx: android.content.Context, voice: PcmAudio,
                             base: PcmAudio, st: AlignState) {
    val dir = File(ctx.filesDir, "align-autosave").apply { mkdirs() }
    fun write(name: String, a: PcmAudio) {
        File(dir, "$name.f32").outputStream().buffered().use { os ->
            val buf = ByteBuffer.allocate(8192 * 4).order(ByteOrder.LITTLE_ENDIAN)
            var i = 0
            while (i < a.data.size) {
                buf.clear()
                val n = min(8192, a.data.size - i)
                for (j in 0 until n) buf.putFloat(a.data[i + j])
                os.write(buf.array(), 0, n * 4); i += n
            }
        }
        File(dir, "$name.meta").writeText("${a.name}\n${a.sampleRate}\n${a.channels}\n")
    }
    write("voice", voice); write("base", base)
    File(dir, "settings.txt").writeText(listOf(
        st.offsetSec, st.voiceGainDb, st.baseGainDb, st.voiceMuted,
        st.baseMuted, st.soloVoice, st.soloBase, st.stretchPercent,
        st.reverbMix, st.includeIntro,
        st.sectionDeltas.joinToString(";") { "${it.first}:${it.second}" },
    ).joinToString("\n"))
}

private fun loadAlignProject(ctx: android.content.Context):
        Triple<PcmAudio, PcmAudio, AlignState>? = runCatching {
    val dir = File(ctx.filesDir, "align-autosave")
    fun read(name: String): PcmAudio {
        val lines = File(dir, "$name.meta").readLines()
        val bytes = File(dir, "$name.f32").readBytes()
        val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val data = FloatArray(fb.remaining()).also { fb.get(it) }
        return PcmAudio(lines[0], lines[1].toInt(), lines[2].toInt(), data)
    }
    val l = File(dir, "settings.txt").readLines()
    val deltas = l.getOrNull(10)?.takeIf { it.isNotBlank() }?.split(";")
        ?.map { val p = it.split(":"); p[0].toDouble() to p[1].toDouble() }
        ?: emptyList()
    Triple(read("voice"), read("base"), AlignState(
        offsetSec = l[0].toDouble(), voiceGainDb = l[1].toFloat(),
        baseGainDb = l[2].toFloat(), voiceMuted = l[3].toBoolean(),
        baseMuted = l[4].toBoolean(), soloVoice = l[5].toBoolean(),
        soloBase = l[6].toBoolean(), stretchPercent = l[7].toFloat(),
        reverbMix = l[8].toFloat(), includeIntro = l[9].toBoolean(),
        sectionDeltas = deltas))
}.getOrNull()

@Composable
fun AlignPanel(current: PcmAudio, originLabel: String?,
               onToast: (String) -> Unit,
               onBusy: (String?, Float) -> Unit,
               onOpenInEditor: (PcmAudio) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var voice by remember { mutableStateOf(current) }
    var base by remember { mutableStateOf<PcmAudio?>(null) }
    var analysis by remember { mutableStateOf<AlignAnalysis?>(null) }
    var st by remember { mutableStateOf(AlignState()) }
    var history by remember { mutableStateOf(listOf(AlignState())) }
    var histIndex by remember { mutableIntStateOf(0) }
    var rendered by remember { mutableStateOf<Pair<PcmAudio, Double>?>(null) }
    var format by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("WAV") }
    var loopPreview by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    val player = PlaybackHub.player // v1.2.5: stessa notifica media
    var playing by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf(false) }

    fun push(new: AlignState) {
        st = new
        var h = history.take(histIndex + 1) + new
        if (h.size > 40) h = h.drop(h.size - 40)
        history = h; histIndex = h.size - 1
        rendered = null
        val b = base
        if (b != null) scope.launch(Dispatchers.IO) {
            runCatching { saveAlignProject(ctx, voice, b, new) }
        }
    }
    fun nameOf(uri: Uri): String {
        var name: String? = null
        runCatching {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) name = c.getString(i)
            }
        }
        return (name ?: "Audio").substringBeforeLast('.').ifBlank { "Audio" }
    }
    val basePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onBusy("Importo base karaoke", 0f)
            scope.launch {
                try {
                    val decoded = withContext(Dispatchers.IO) {
                        decodeAudio(ctx, uri, nameOf(uri)) { onBusy("Importo base karaoke", it) }
                    }
                    base = decoded; analysis = null; rendered = null
                    onToast("Base importata: ${decoded.name} ${fmtTime(decoded.durationSec)}. " +
                        "Ora tocca Analizza e proponi allineamenti.")
                    scope.launch(Dispatchers.IO) {
                        runCatching { saveAlignProject(ctx, voice, decoded, st) } }
                } catch (e: Exception) { onToast("Import base fallito: ${e.message}") }
                finally { onBusy(null, 0f) }
            }
        }
    }
    val voicePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onBusy("Importo voce", 0f)
            scope.launch {
                try {
                    val decoded = withContext(Dispatchers.IO) {
                        decodeAudio(ctx, uri, nameOf(uri)) { onBusy("Importo voce", it) }
                    }
                    voice = decoded; analysis = null; rendered = null
                    onToast("Voce importata: ${decoded.name} ${fmtTime(decoded.durationSec)}")
                } catch (e: Exception) { onToast("Import voce fallito: ${e.message}") }
                finally { onBusy(null, 0f) }
            }
        }
    }
    LaunchedEffect(Unit) {
        if (!restored) {
            restored = true
            val saved = withContext(Dispatchers.IO) { loadAlignProject(ctx) }
            if (saved != null && base == null) {
                voice = saved.first; base = saved.second; st = saved.third
                history = listOf(saved.third); histIndex = 0
                onToast("Progetto allineamento ripristinato dall'autosave")
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) { playing = player.playing || player.paused; delay(200) }
    }
    // Cambiare scheda non ferma l'anteprima: continua in background

    fun settings() = MixSettings(
        offsetSec = st.offsetSec, voiceGainDb = st.voiceGainDb.toDouble(),
        baseGainDb = st.baseGainDb.toDouble(), voiceMuted = st.voiceMuted,
        baseMuted = st.baseMuted, soloVoice = st.soloVoice,
        soloBase = st.soloBase, stretchPercent = st.stretchPercent.toDouble(),
        voiceStartSec = analysis?.voiceStartSec ?: 0.0,
        includeIntro = st.includeIntro, sectionDeltas = st.sectionDeltas,
        reverbMix = st.reverbMix.toDouble())

    suspend fun render(): Pair<PcmAudio, Double>? {
        val b = base ?: return null
        rendered?.let { return it }
        val r = withContext(Dispatchers.Default) { renderMix(voice, b, settings()) }
        rendered = r
        return r
    }
    fun preview(fromEntry: Boolean) {
        if (base == null) { onToast("Prima importa la base karaoke"); return }
        scope.launch {
            onBusy("Preparo anteprima mix", 0f)
            try {
                val (mix, voiceZeroAt) = render() ?: return@launch
                val entry = voiceZeroAt + (analysis?.voiceStartSec ?: 0.0)
                val startSec = if (fromEntry) max(0.0, entry - 5.0) else 0.0
                val endSec = if (fromEntry)
                    min(mix.durationSec, entry + 20.0) else mix.durationSec
                playing = true
                // v1.4.1: permesso notifiche chiesto via PlaybackHub
                // (prima questo percorso non lo chiedeva mai); se il
                // servizio foreground non parte, l'audio non parte.
                PlaybackHub.play(ctx, mix, (startSec * mix.sampleRate).toInt(),
                    (endSec * mix.sampleRate).toInt(), loopPreview,
                    mix.name, "Anteprima mix allineamento" +
                        if (loopPreview) " · Loop attivo" else "")
                onToast("Anteprima mix da ${fmtTime(startSec)}" +
                    if (loopPreview) " in loop" else "")
            } catch (e: Exception) { onToast("Anteprima fallita: ${e.message}") }
            finally { onBusy(null, 0f) }
        }
    }
    fun exportAudio(audio: PcmAudio, label: String) {
        scope.launch {
            onBusy("Export $label $format", 0f)
            try {
                val ext = format.lowercase()
                val safe = audio.name.replace(Regex("[^A-Za-z0-9 _-]"), "_")
                val outFile = File(ctx.cacheDir, "$safe.$ext")
                withContext(Dispatchers.IO) {
                    outFile.outputStream().buffered().use { os ->
                        when (format) {
                            "WAV" -> writeWav(audio, 16, true, os)
                            "FLAC" -> writeFlac(audio, 16, true, os) {
                                onBusy("Export $label FLAC", it) }
                            else -> writeMp3(audio, 192, os) {
                                onBusy("Export $label MP3", it) }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, outFile.name)
                            put(MediaStore.Downloads.MIME_TYPE, when (format) {
                                "WAV" -> "audio/wav"; "FLAC" -> "audio/flac"
                                else -> "audio/mpeg" })
                            put(MediaStore.Downloads.RELATIVE_PATH, "Download/AudioLibera")
                        }
                        val uri = ctx.contentResolver.insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        if (uri != null) ctx.contentResolver.openOutputStream(uri)
                            ?.use { os -> outFile.inputStream().use { it.copyTo(os) } }
                    }
                }
                onToast("Esportato Download/AudioLibera/${outFile.name}")
                AppState.addLog("Allinea: export $label $format ${outFile.name}")
            } catch (e: Exception) { onToast("Export fallito: ${e.message}") }
            finally { onBusy(null, 0f) }
        }
    }
    fun sendSuite(pkg: String, label: String) {
        scope.launch {
            try {
                val installed = runCatching {
                    ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess
                if (!installed) { onToast("$label non è installata"); return@launch }
                val (mix, _) = render() ?: run {
                    onToast("Prima importa la base"); return@launch }
                val tmp = File(ctx.cacheDir, "mix_allineato.wav")
                withContext(Dispatchers.IO) {
                    tmp.outputStream().buffered().use { writeWav(mix, 16, true, it) }
                }
                val uri = FileProvider.getUriForFile(ctx,
                    "${ctx.packageName}.fileprovider", tmp)
                ctx.startActivity(Intent(Intent.ACTION_SEND).apply {
                    type = "audio/wav"; setPackage(pkg)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(com.davide.audiolibera.SuiteContract.EXTRA_ORIGIN, "AudioLibera")
                    putExtra(com.davide.audiolibera.SuiteContract.EXTRA_TITLE, mix.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
            } catch (e: Exception) { onToast("Invio a $label fallito: ${e.message}") }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlignCard {
            Text("Allinea base e voce", style = MaterialTheme.typography.titleMedium)
            Text("Importa la base karaoke e la tua registrazione: l'app analizza " +
                "inizio canto, attacchi e sezioni sul telefono (niente internet, " +
                "niente cloud) e propone gli allineamenti. La scelta finale è " +
                "del tuo orecchio, in loop." +
                (originLabel?.let { " Audio attuale arrivato da $it." } ?: ""),
                style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteButton(onClick = { basePicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                    Icon(Icons.Filled.LibraryMusic, null); Spacer(Modifier.width(4.dp))
                    Text("Importa base", maxLines = 2)
                }
                SuiteOutlinedButton(onClick = { voicePicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                    Icon(Icons.Filled.Mic, null); Spacer(Modifier.width(4.dp))
                    Text("Importa voce", maxLines = 2)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SuiteOutlinedButton(onClick = {
                    val b = base
                    if (b != null) { base = voice; voice = b; analysis = null
                        rendered = null; onToast("Voce e base scambiate") }
                    else { base = voice; onToast("Audio attuale usato come base: " +
                        "ora importa la voce") }
                }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
                    Icon(Icons.Filled.SwapHoriz, null); Spacer(Modifier.width(4.dp))
                    Text("Scambia ruoli", maxLines = 2)
                }
                Text("Registrare sopra la base: registra dall'editor con la base " +
                    "in cuffia, poi importa la voce qui (latenza del telefono " +
                    "da correggere con l'offset).",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f))
            }
        }

        val b = base
        if (b != null) {
            val viewSec = max(voice.durationSec,
                b.durationSec - st.offsetSec) + max(0.0, st.offsetSec)
            AlignCard {
                TrackWave("Voce", voice, max(0.0, st.offsetSec), viewSec,
                    Color(0xFF6EE7A8))
                TrackWave("Base (trascina per spostare)", b, 0.0, viewSec,
                    Color(0xFF4DD0E1)) { dragSec ->
                    // Trascinare la base a destra = entra più tardi = offset minore
                    st = st.copy(offsetSec = st.offsetSec - dragSec)
                    rendered = null
                }
                Text("Offset base: ${"%.3f".format(st.offsetSec)} s · la voce entra a " +
                    fmtTime((analysis?.voiceStartSec ?: 0.0) + st.offsetSec) +
                    " sulla base",
                    style = MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-100, -10, -1, 1, 10, 100).forEach { ms ->
                        SuiteOutlinedButton(onClick = {
                            push(st.copy(offsetSec = st.offsetSec + ms / 1000.0))
                        }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("${if (ms > 0) "+" else ""}$ms ms",
                                maxLines = 2)
                        }
                    }
                    SuiteOutlinedButton(onClick = {
                        if (histIndex > 0) { histIndex--; st = history[histIndex]
                            rendered = null }
                    }, enabled = histIndex > 0,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Icon(Icons.Filled.Undo, "Annulla regolazione")
                        Text(" Annulla", maxLines = 2)
                    }
                    SuiteOutlinedButton(onClick = {
                        if (histIndex < history.size - 1) {
                            histIndex++; st = history[histIndex]; rendered = null }
                    }, enabled = histIndex < history.size - 1,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Icon(Icons.Filled.Redo, "Ripristina regolazione")
                        Text(" Ripristina", maxLines = 2)
                    }
                }
                SuiteButton(onClick = {
                    onBusy("Analisi allineamento locale", 0f)
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.Default) {
                                analyzeAlignment(voice, b) }
                            analysis = result
                            AppState.addLog("Allinea: voce ${result.voiceStartSec}s " +
                                "BPM ${result.voiceBpm}/${result.baseBpm} " +
                                "candidati ${result.candidates.map { it.offsetSec }}")
                            onToast("Analisi pronta: ${result.candidates.size} " +
                                "allineamenti proposti, ascoltali in loop")
                        } catch (e: Exception) {
                            onToast("Analisi fallita: ${e.message}")
                        } finally { onBusy(null, 0f) }
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Analizza e proponi allineamenti",
                        maxLines = 2)
                }
            }

            analysis?.let { an ->
                AlignCard {
                    Text("Allineamenti proposti",
                        style = MaterialTheme.typography.titleLarge)
                    Text("Inizio canto ${fmtTime(an.voiceStartSec)} · tempo voce " +
                        "~${an.voiceBpm.roundToInt()} BPM · base " +
                        "~${an.baseBpm.roundToInt()} BPM · residuo base nella " +
                        "registrazione: ${if (an.residualScore > 0.03) "presente" else "assente"}",
                        style = MaterialTheme.typography.bodyMedium)
                    an.candidates.forEachIndexed { i, c ->
                        val selected = abs(st.offsetSec - c.offsetSec) < 0.005
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface),
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${i + 1}. Offset ${"%.3f".format(c.offsetSec)} s · " +
                                    "affidabilità ${c.confidence}% · ${c.method}",
                                    style = MaterialTheme.typography.titleMedium)
                                Text(c.explanation,
                                    style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SuiteButton(onClick = {
                                        push(st.copy(offsetSec = c.offsetSec))
                                        onToast("Candidato ${i + 1} applicato: " +
                                            "ascolta l'anteprima in loop")
                                    }, modifier = Modifier.weight(1f)) {
                                        Text("Usa questo", maxLines = 2)
                                    }
                                    SuiteOutlinedButton(onClick = {
                                        push(st.copy(offsetSec = c.offsetSec))
                                        preview(true)
                                    }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.PlayArrow, null)
                                        Text(" Ascolta", maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                    an.advice.forEach { Text("• $it",
                        style = MaterialTheme.typography.bodySmall) }
                }
            }

            AlignCard {
                Text("Mix", style = MaterialTheme.typography.titleMedium)
                Text("Volume voce ${"%.1f".format(st.voiceGainDb)} dB",
                    style = MaterialTheme.typography.bodyMedium)
                Slider(st.voiceGainDb, { st = st.copy(voiceGainDb = it); rendered = null },
                    valueRange = -24f..12f,
                    onValueChangeFinished = { push(st) })
                Text("Volume base ${"%.1f".format(st.baseGainDb)} dB",
                    style = MaterialTheme.typography.bodyMedium)
                Slider(st.baseGainDb, { st = st.copy(baseGainDb = it); rendered = null },
                    valueRange = -24f..12f,
                    onValueChangeFinished = { push(st) })
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuiteFilterChip(selected = st.voiceMuted,
                        onClick = { push(st.copy(voiceMuted = !st.voiceMuted)) },
                        label = { Text("Muta voce", maxLines = 2) })
                    SuiteFilterChip(selected = st.baseMuted,
                        onClick = { push(st.copy(baseMuted = !st.baseMuted)) },
                        label = { Text("Muta base", maxLines = 2) })
                    SuiteFilterChip(selected = st.soloVoice,
                        onClick = { push(st.copy(soloVoice = !st.soloVoice,
                            soloBase = false)) },
                        label = { Text("Solo voce", maxLines = 2) })
                    SuiteFilterChip(selected = st.soloBase,
                        onClick = { push(st.copy(soloBase = !st.soloBase,
                            soloVoice = false)) },
                        label = { Text("Solo base", maxLines = 2) })
                    SuiteFilterChip(selected = st.includeIntro,
                        onClick = { push(st.copy(includeIntro = !st.includeIntro)) },
                        label = { Text("Intro base", maxLines = 2) })
                }
                Text("Adattamento tempo base ${"%.1f".format(st.stretchPercent)}% " +
                    "(+ rallenta, senza cambio tonalità, WSOLA)",
                    style = MaterialTheme.typography.bodyMedium)
                Slider(st.stretchPercent,
                    { st = st.copy(stretchPercent = it); rendered = null },
                    valueRange = -12f..12f,
                    onValueChangeFinished = { push(st) })
                analysis?.let { an ->
                    SuiteOutlinedButton(onClick = {
                        push(st.copy(
                            stretchPercent = an.suggestedStretchPercent.toFloat()))
                        onToast("Tempo consigliato applicato: " +
                            "${"%.1f".format(an.suggestedStretchPercent)}%")
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Usa tempo consigliato " +
                            "${"%.1f".format(an.suggestedStretchPercent)}%",
                            maxLines = 2)
                    }
                }
                Text("Riverbero voce (preset Karaoke) " +
                    "${(st.reverbMix * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium)
                Slider(st.reverbMix, { st = st.copy(reverbMix = it); rendered = null },
                    valueRange = 0f..0.5f,
                    onValueChangeFinished = { push(st) })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SuiteButton(onClick = { preview(true) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(4.dp))
                        Text("Anteprima entrata", maxLines = 2)
                    }
                    SuiteOutlinedButton(onClick = { preview(false) },
                        modifier = Modifier.weight(1f)) {
                        Text("▶ Mix intero", maxLines = 2)
                    }
                    SuiteFilterChip(selected = loopPreview,
                        onClick = { loopPreview = !loopPreview },
                        label = { Icon(Icons.Filled.Repeat, null)
                            Text("Loop", maxLines = 2) })
                }
                if (playing) SuiteOutlinedButton(onClick = {
                    PlaybackHub.stop(ctx); playing = false
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Stop, null); Spacer(Modifier.width(4.dp))
                    Text("Ferma anteprima", maxLines = 2)
                }
            }

            analysis?.let { an ->
                AlignCard {
                    Text("Sezioni e deriva", style = MaterialTheme.typography.titleMedium)
                    Text("Se la base deriva rispetto alla voce, aggiungi un " +
                        "marcatore a una sezione voce e correggi solo lì " +
                        "(interpolazione morbida tra marcatori). Sezioni base: " +
                        an.baseSectionsSec.joinToString(" · ") { fmtTime(it) },
                        style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        an.voiceSectionsSec.forEach { sec ->
                            SuiteOutlinedButton(onClick = {
                                if (st.sectionDeltas.none { abs(it.first - sec) < 0.1 })
                                    push(st.copy(sectionDeltas =
                                        st.sectionDeltas + (sec to 0.0)))
                            }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                Text("+ Sezione ${fmtTime(sec)}",
                                    maxLines = 2)
                            }
                        }
                    }
                    st.sectionDeltas.sortedBy { it.first }.forEach { (sec, delta) ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${fmtTime(sec)}: ${"%+.0f".format(delta * 1000)} ms",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f))
                            listOf(-50, -10, 10, 50).forEach { ms ->
                                SuiteOutlinedButton(onClick = {
                                    push(st.copy(sectionDeltas =
                                        st.sectionDeltas.map {
                                            if (abs(it.first - sec) < 0.1)
                                                it.first to it.second + ms / 1000.0
                                            else it }))
                                }, contentPadding = PaddingValues(
                                    horizontal = 8.dp, vertical = 4.dp)) {
                                    Text("${if (ms > 0) "+" else ""}$ms",
                                        maxLines = 2)
                                }
                            }
                            SuiteOutlinedButton(onClick = {
                                push(st.copy(sectionDeltas =
                                    st.sectionDeltas.filter {
                                        abs(it.first - sec) >= 0.1 }))
                            }, contentPadding = PaddingValues(
                                horizontal = 8.dp, vertical = 4.dp)) {
                                Text("Via", maxLines = 2)
                            }
                        }
                    }
                }
            }

            AlignCard {
                Text("Export mix e tracce", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WAV", "FLAC", "MP3").forEach { f ->
                        SuiteFilterChip(selected = format == f, onClick = { format = f },
                            label = { Text(f, maxLines = 2) },
                            modifier = Modifier.weight(1f))
                    }
                }
                SuiteButton(onClick = {
                    scope.launch {
                        onBusy("Preparo mix", 0f)
                        val r = render()
                        onBusy(null, 0f)
                        if (r != null) exportAudio(r.first, "mix")
                        else onToast("Prima importa la base")
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Esporta mix $format in Download/AudioLibera",
                        maxLines = 2)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuiteOutlinedButton(onClick = { exportAudio(voice, "voce") },
                        modifier = Modifier.weight(1f)) {
                        Text("Export voce", maxLines = 2)
                    }
                    SuiteOutlinedButton(onClick = { exportAudio(b, "base") },
                        modifier = Modifier.weight(1f)) {
                        Text("Export base", maxLines = 2)
                    }
                }
                SuiteOutlinedButton(onClick = {
                    scope.launch {
                        onBusy("Preparo mix", 0f)
                        val r = render(); onBusy(null, 0f)
                        if (r != null) onOpenInEditor(r.first)
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.FolderOpen, null); Spacer(Modifier.width(4.dp))
                    Text("Apri mix nell'editor (effetti, taglio, export fine)",
                        maxLines = 2)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuiteOutlinedButton(onClick = {
                        sendSuite("com.davide.vocelibera", "VoceLibera")
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp))
                        Text("A VoceLibera", maxLines = 2)
                    }
                    SuiteOutlinedButton(onClick = {
                        sendSuite("com.davide.trascrivilibera", "TrascriviLibera")
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp))
                        Text("A TrascriviLibera", maxLines = 2)
                    }
                }
                Text("Progetto due tracce salvato in automatico sul telefono " +
                    "(autosave): riaprendo Allinea ritrovi voce, base e regolazioni.",
                    style = MaterialTheme.typography.bodySmall)
            }
        } else {
            AlignCard {
                Text("Manca la base karaoke",
                    style = MaterialTheme.typography.titleMedium)
                Text("Voce attuale: ${voice.name} · ${fmtTime(voice.durationSec)}. " +
                    "Importa la base con il pulsante qui sopra, oppure se " +
                    "l'audio attuale è la base, tocca Scambia ruoli.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
