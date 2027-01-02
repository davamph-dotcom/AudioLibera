package com.davide.audiolibera.ui

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.davide.audiolibera.AppState
import com.davide.audiolibera.audio.AccompSettings
import com.davide.audiolibera.audio.Analysis
import com.davide.audiolibera.audio.ChordSegment
import com.davide.audiolibera.audio.HarmonyAnalysis
import com.davide.audiolibera.audio.NOTE_NAMES_IT
import com.davide.audiolibera.audio.analyzeHarmony
import com.davide.audiolibera.audio.renderAccompaniment
import com.davide.audiolibera.audio.EQ_FREQS
import com.davide.audiolibera.audio.MicRecorder
import com.davide.audiolibera.audio.listInputDevices
import com.davide.audiolibera.audio.RecorderConfig
import com.davide.audiolibera.audio.GainMode
import com.davide.audiolibera.audio.PcmAudio
import com.davide.audiolibera.audio.PlaybackHub
import com.davide.audiolibera.audio.RecordingHub
import com.davide.audiolibera.audio.TimeRange
import com.davide.audiolibera.audio.analyze
import com.davide.audiolibera.audio.applyAll
import com.davide.audiolibera.audio.applyRange
import com.davide.audiolibera.audio.applyDelay
import com.davide.audiolibera.audio.applyPitchTempo
import com.davide.audiolibera.audio.pitchTempoSegment
import com.davide.audiolibera.audio.applyReverb
import com.davide.audiolibera.audio.compressorChannel
import com.davide.audiolibera.audio.convertAudio
import com.davide.audiolibera.audio.dbToLin
import com.davide.audiolibera.audio.declipChannel
import com.davide.audiolibera.audio.decodeAudio
import com.davide.audiolibera.audio.detectClipZones
import com.davide.audiolibera.audio.detectSilences
import com.davide.audiolibera.audio.eqChannel
import com.davide.audiolibera.audio.fadeRange
import com.davide.audiolibera.audio.fmtTime
import com.davide.audiolibera.audio.gateChannel
import com.davide.audiolibera.audio.highPass
import com.davide.audiolibera.audio.limiterChannel
import com.davide.audiolibera.audio.listProjects
import com.davide.audiolibera.audio.loadProject
import com.davide.audiolibera.audio.noiseProfile
import com.davide.audiolibera.audio.normalizePeak
import com.davide.audiolibera.audio.normalizeRms
import com.davide.audiolibera.audio.peakOf
import com.davide.audiolibera.audio.clipPercentOf
import com.davide.audiolibera.audio.safetyLimit
import com.davide.audiolibera.audio.linToDb
import com.davide.audiolibera.audio.removeDc
import com.davide.audiolibera.audio.resampleChannel
import com.davide.audiolibera.audio.saveProject
import com.davide.audiolibera.audio.softLimitChannel
import com.davide.audiolibera.audio.spectralDenoiseChannel
import com.davide.audiolibera.audio.spectrumDb
import com.davide.audiolibera.audio.writeFlac
import com.davide.audiolibera.audio.writeMp3
import com.davide.audiolibera.audio.writeWav
import com.davide.audiolibera.audio.enhanceStem
import com.davide.audiolibera.audio.isWeakStem
import com.davide.audiolibera.StemHandoff
import com.davide.audiolibera.SuiteContract
import com.davide.audiolibera.stemReturnFileName
import android.content.ActivityNotFoundException
import android.content.ClipData
import com.davide.audiolibera.ui.theme.AppPalette
import com.davide.audiolibera.ui.theme.AudioLiberaTheme
import com.davide.audiolibera.ui.theme.BackgroundStyle
import com.davide.audiolibera.ui.theme.ThemeMode
import com.davide.audiolibera.ui.theme.isDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Stato condiviso shell/editor per back coerente.
private object EditorFlags {
    // Stato Compose: la radice reagisce per mettere in pausa lo
    // sfondo animato durante riproduzione/registrazione/elaborazione.
    var dirty by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var recording by mutableStateOf(false)
    var playing by mutableStateOf(false)
    // v1.6.0: sezione aperta condivisa shell/editor (Indietro coerente
    // e stato conservato cambiando sezione/Aspetto). Indici legacy:
    // 0 Consigli 1 Modifica 2 Effetti 3 Silenzi 4 Analisi 5 Export
    // 6 Cronologia 7 Progetti 8 Allinea 9 Strumenti.
    val tabState = mutableIntStateOf(0)
    val editorTabState = mutableIntStateOf(0)
    // v1.6.1 UI ibrida: in Editor le sezioni stanno chiuse dietro
    // il pulsante "Sezioni" (schema B); Indietro le richiude prima
    // di tornare indietro/uscire.
    val sectionsOpenState = mutableStateOf(false)
}

/**
 * Sezioni v1.6.0 (piano UI suite, una app alla volta): menu
 * "Cosa vuoi fare?" con una sezione alla volta. Editor è la prima
 * schermata (azione principale) e conserva le sue sotto-sezioni
 * esistenti (Consigli/Modifica/Effetti/Silenzi/Analisi/Cronologia);
 * Strumenti, Allinea base e voce, Progetti ed Export sono le altre
 * sezioni esistenti promosse in testa. Nessuna funzione rimossa:
 * waveform, selezione, cronologia e transport restano gli stessi e
 * lo stato (audio, campi rememberSaveable dei pannelli, ultima
 * sotto-sezione Editor) si conserva cambiando sezione.
 */
enum class AudioSection(val label: String) {
    EDITOR("Editor"), STRUMENTI("Strumenti"),
    ALLINEA("Allinea base e voce"), PROGETTI("Progetti"),
    EXPORT("Export")
}

/** Sezione principale: prima schermata e destinazione di Indietro. */
internal fun audioPrimarySection(): AudioSection = AudioSection.EDITOR

/** Sotto-sezioni esistenti dell'Editor: (indice legacy, etichetta). */
internal val audioEditorSubTabs: List<Pair<Int, String>> = listOf(
    0 to "Consigli", 1 to "Modifica", 2 to "Effetti",
    3 to "Silenzi", 4 to "Analisi", 6 to "Cronologia")

internal fun audioSectionForTab(tab: Int): AudioSection = when (tab) {
    9 -> AudioSection.STRUMENTI
    8 -> AudioSection.ALLINEA
    7 -> AudioSection.PROGETTI
    5 -> AudioSection.EXPORT
    else -> AudioSection.EDITOR
}

/** Indice legacy da aprire per una sezione; Editor riapre l'ultima
 *  sotto-sezione usata (stato in memoria, mai azzerato). */
internal fun audioTabForSection(section: AudioSection,
                                lastEditorTab: Int): Int = when (section) {
    AudioSection.EDITOR ->
        if (audioEditorSubTabs.any { it.first == lastEditorTab })
            lastEditorTab else 0
    AudioSection.STRUMENTI -> 9
    AudioSection.ALLINEA -> 8
    AudioSection.PROGETTI -> 7
    AudioSection.EXPORT -> 5
}

/**
 * UI ibrida v1.6.1 (approvata da Davide dopo lo screenshot v1.6.0:
 * la card "Cosa vuoi fare?" occupava troppo e la waveform non si
 * vedeva). In Editor con audio aperto schema B collassabile: barra
 * sottile sezione attiva/stato + pulsante Sezioni, waveform subito
 * sotto a piena larghezza, transport sempre visibile in fondo.
 * Nelle altre sezioni (e senza audio) schema A compatto: stato in
 * una riga scorribile + chip piccoli scorrevoli, sempre visibili.
 */
internal fun audioUsesCollapsibleBar(section: AudioSection,
                                     hasAudio: Boolean): Boolean =
    section == AudioSection.EDITOR && hasAudio

/** Descrizione breve della sezione aperta (riga scorribile). */
internal fun audioSectionHint(section: AudioSection): String =
    when (section) {
        AudioSection.EDITOR -> "Editor: onda, selezione, Consigli, " +
            "Modifica, Effetti, Silenzi, Analisi e Cronologia."
        AudioSection.STRUMENTI -> "Strumenti: accordi, tonalità e " +
            "accompagnamento sintetizzato (basso, piano, archi), " +
            "DSP dichiarato, tutto offline."
        AudioSection.ALLINEA -> "Allinea base e voce: importa la " +
            "base, allinea la voce e renderizza il mix."
        AudioSection.PROGETTI -> "Progetti: salva, riapri e gestisci " +
            "i progetti sul telefono."
        AudioSection.EXPORT -> "Export: WAV, FLAC e MP3, " +
            "condivisione e rimando stem a VoceLibera."
    }

/**
 * Stato di processo dei pannelli (v1.6.0): cambiando sezione i
 * risultati calcolati e i campi non si perdono. Le analisi sono
 * legate all'oggetto audio: aprire/modificare un altro audio le
 * azzera, mai risultati applicati al file sbagliato.
 */
private object StrumentiSession {
    var audioRef: PcmAudio? = null
    val analysisState = mutableStateOf<HarmonyAnalysis?>(null)
    val segmentsState = mutableStateOf<List<ChordSegment>>(emptyList())
    val analyzingState = mutableStateOf(false)
    val errorState = mutableStateOf<String?>(null)
    val editIndexState = mutableIntStateOf(-1)
    fun bind(a: PcmAudio) {
        if (audioRef !== a) {
            audioRef = a
            analysisState.value = null
            segmentsState.value = emptyList()
            analyzingState.value = false
            errorState.value = null
            editIndexState.intValue = -1
        }
    }
}

private object EffectsSession {
    val eqState = mutableStateOf(FloatArray(5))
    val eqTickState = mutableIntStateOf(0)
}

private object SilenceSession {
    var audioRef: PcmAudio? = null
    val silencesState = mutableStateOf<List<TimeRange>>(emptyList())
    fun bind(a: PcmAudio) {
        if (audioRef !== a) {
            audioRef = a
            silencesState.value = emptyList()
        }
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.suiteExpand(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) { Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() } }
}

@Composable
fun AudioLiberaApp(incoming: com.davide.audiolibera.IncomingShare?) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    var palette by remember { mutableStateOf(runCatching {
        AppPalette.valueOf(prefs.getString("palette", AppPalette.DYNAMIC.name)!!)
    }.getOrDefault(AppPalette.DYNAMIC)) }
    var background by remember { mutableStateOf(runCatching {
        BackgroundStyle.valueOf(prefs.getString("background_style", BackgroundStyle.CERCHI.name)!!)
    }.getOrDefault(BackgroundStyle.CERCHI)) }
    var themeMode by remember { mutableStateOf(runCatching {
        ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SISTEMA.name)!!)
    }.getOrDefault(ThemeMode.SISTEMA)) }
    var glassIntensity by remember { mutableFloatStateOf(prefs.getFloat("glass_intensity", 0.85f)) }
    var animated by remember { mutableStateOf(prefs.getBoolean("animated_bg", true)) }
    var motionEnabled by remember {
        mutableStateOf(SuiteMotionPrefs.isEnabled(ctx)) }
    var motionStyle by remember {
        mutableStateOf(SuiteMotionPrefs.style(ctx)) }
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var showQuickPanel by remember { mutableStateOf(false) }
    var quickHintSeen by remember {
        mutableStateOf(prefs.getBoolean(QuickPanelLogic.HINT_KEY, false)) }
    fun dismissQuickHint() {
        quickHintSeen = true
        prefs.edit().putBoolean(QuickPanelLogic.HINT_KEY, true).apply()
    }
    var showExit by remember { mutableStateOf(false) }

    AudioLiberaTheme(background = background, themeMode = themeMode,
        palette = palette, glassIntensity = glassIntensity) {
        val dark = isDarkTheme(themeMode)
        val view = LocalView.current
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val c = WindowCompat.getInsetsController(window, view)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
        }
        BackHandler {
            when {
                showExit -> showExit = false
                // Indietro chiude solo il pannello rapido, editor intatto.
                showQuickPanel -> showQuickPanel = false
                showAppearance -> { AppState.addLog("Back: Aspetto -> editor"); showAppearance = false }
                // Indietro richiude le Sezioni (schema B) restando
                // in Editor con waveform piena.
                EditorFlags.sectionsOpenState.value -> {
                    EditorFlags.sectionsOpenState.value = false
                    AppState.addLog("Back: Sezioni chiuse")
                }
                // Indietro da una sezione secondaria torna a Editor
                // (ultima sotto-sezione), senza perdere stato.
                audioSectionForTab(EditorFlags.tabState.intValue) !=
                    audioPrimarySection() -> {
                    EditorFlags.tabState.intValue = audioTabForSection(
                        audioPrimarySection(),
                        EditorFlags.editorTabState.intValue)
                    AppState.addLog("Back: sezione -> Editor")
                }
                else -> { AppState.addLog("Back: conferma uscita dirty=${EditorFlags.dirty} busy=${EditorFlags.busy}")
                    showExit = true }
            }
        }
        if (showExit) {
            val warn = when {
                // v1.4.1: uscire NON ferma la registrazione: continua
                // in background (FGS microphone), Pausa/Stop in notifica.
                EditorFlags.recording -> "La registrazione continua in " +
                    "background: la controlli da notifica (Pausa/" +
                    "Riprendi/Stop e salva) e dall'indicatore " +
                    "microfono di sistema."
                EditorFlags.busy -> "Elaborazione in corso: uscire la interrompe."
                // v1.4.1: uscire NON ferma la riproduzione: continua
                // in background con notifica/lockscreen/cuffie.
                EditorFlags.playing -> "La riproduzione continua in " +
                    "background: la controlli da notifica, schermata " +
                    "di blocco e cuffie (Stop nella notifica per fermarla)." +
                    if (EditorFlags.dirty) " Modifiche non salvate in " +
                        "un progetto (l'autosave resta sul telefono)." else ""
                EditorFlags.dirty -> "Ci sono modifiche non salvate in un progetto (l'autosave resta sul telefono)."
                else -> "Vuoi chiudere l'app?"
            }
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(32.dp),
                onDismissRequest = { showExit = false },
                title = { Text("Uscire da AudioLibera?") },
                text = { Text(warn) },
                confirmButton = { SuiteTextButton(onClick = {
                    AppState.addLog("Uscita confermata: playing=" +
                        "${EditorFlags.playing} recording=" +
                        "${EditorFlags.recording} (servizi/notifiche " +
                        "restano se sta suonando/registrando)")
                    showExit = false; (ctx as? Activity)?.finish()
                }) { Text("Esci") } },
                dismissButton = { SuiteTextButton(onClick = { showExit = false }) { Text("Annulla") } },
            )
        }
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            LocalSuiteMotionEnabled provides
                (motionEnabled && rememberSystemAnimationsEnabled()),
            LocalSuiteMotionStyle provides motionStyle,
        ) {
            SuiteMotionWarmUp()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val compact = maxHeight < 480.dp || maxWidth < 340.dp
                // Sfondo in pausa automatica con riproduzione,
                // registrazione o elaborazione attive: niente CPU
                // rubata ad audio/editor (SuiteMotion).
                AppBackground(background, dark, animate = animated &&
                    !compact && !EditorFlags.playing &&
                    !EditorFlags.recording && !EditorFlags.busy)
                if (!showAppearance) Box(Modifier.fillMaxSize().background(
                    // Fix v1.1.1: nel tema vetro background è Transparent
                    // (nero alpha 0): copy(alpha) creava un velo nero 90%
                    // sopra il tema chiaro -> titolo nero su nero, card
                    // grigie slavate (screenshot Davide). Colore esplicito.
                    (if (dark) Color(0xFF11131C) else Color(0xFFF7F7FC))
                        .copy(alpha = 0.93f)))
                if (showAppearance) {
                    AppearanceScreen(
                        background = background,
                        onBackground = { background = it
                            prefs.edit().putString("background_style", it.name).apply() },
                        themeMode = themeMode,
                        onThemeMode = { themeMode = it
                            prefs.edit().putString("theme_mode", it.name).apply() },
                        palette = palette,
                        onPalette = { palette = it
                            prefs.edit().putString("palette", it.name).apply() },
                        animated = animated,
                        onAnimated = { animated = it
                            prefs.edit().putBoolean("animated_bg", it).apply() },
                        glassIntensity = glassIntensity,
                        onGlassIntensity = { glassIntensity = it
                            prefs.edit().putFloat("glass_intensity", it).apply() },
                        motionEnabled = motionEnabled,
                        onMotionEnabled = { motionEnabled = it },
                        motionStyle = motionStyle,
                        onMotionStyle = { motionStyle = it },
                        onBack = { showAppearance = false },
                        onMessage = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() },
                    )
                } else {
                    EditorContent(incoming, dark,
                        onOpenAppearance = {
                            showAppearance = true
                            AppState.addLog("Aspetto: aperto da header") },
                        onOpenQuickPanel = {
                            dismissQuickHint(); showQuickPanel = true },
                        showQuickHint = !showQuickPanel &&
                            QuickPanelLogic.shouldShowHint(quickHintSeen),
                        onDismissQuickHint = { dismissQuickHint() })
                }
                // Pannello rapido sopra l'editor: cambi immediati,
                // waveform/riproduzione/registrazione intatte.
                QuickPanelSheet(
                    visible = showQuickPanel && !showAppearance,
                    themeMode = themeMode,
                    onThemeMode = { themeMode = it
                        prefs.edit().putString("theme_mode", it.name).apply() },
                    motionEnabled = motionEnabled,
                    onMotionEnabled = {
                        motionEnabled = it
                        SuiteMotionPrefs.setEnabled(ctx, it)
                    },
                    motionStyle = motionStyle,
                    onMotionStyle = {
                        motionStyle = it
                        SuiteMotionPrefs.setStyle(ctx, it)
                    },
                    background = background,
                    onBackground = { background = it
                        prefs.edit().putString("background_style", it.name).apply() },
                    onOpenAppearance = {
                        showQuickPanel = false
                        showAppearance = true
                    },
                    onDismiss = { showQuickPanel = false },
                )
                // v1.2.2 (Davide): NIENTE gear flottante in AudioLibera,
                // occupava spazio e rubava visuale. Ingranaggio compatto
                // nell'header (eccezione funzionale voluta da Davide
                // rispetto al gear flottante delle altre app suite).
            }
        }
    }
}

private fun displayName(ctx: Context, uri: Uri): String {
    var name: String? = null
    runCatching {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) name = c.getString(idx)
        }
    }
    return (name ?: uri.lastPathSegment ?: "Audio").substringBeforeLast('.')
        .ifBlank { "Audio" }
}

/** Riconosce il formato dai primi byte (WhatsApp .opus con mime generico). */
private fun sniffFormat(head: ByteArray, name: String, mime: String?): String {
    fun starts(s: String) = head.size >= s.length &&
        String(head, 0, s.length, Charsets.US_ASCII) == s
    return when {
        starts("OggS") -> if (String(head, Charsets.US_ASCII).contains("OpusHead"))
            "Ogg Opus (.opus)" else "Ogg"
        starts("RIFF") -> "WAV"
        starts("fLaC") -> "FLAC"
        starts("ID3") || (head.size > 1 && head[0] == 0xFF.toByte() &&
            (head[1].toInt() and 0xE0) == 0xE0) -> "MP3/AAC"
        head.size > 8 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp" -> "M4A/MP4"
        name.endsWith(".opus", true) -> "Ogg Opus (.opus)"
        name.endsWith(".ogg", true) -> "Ogg"
        mime != null -> mime
        else -> "sconosciuto"
    }
}

/**
 * Copia subito l'URI condiviso in cache (il permesso temporaneo può
 * scadere), con nome originale e sniffing del contenuto.
 * Ritorna (file, nomeVisualizzato, formatoRiconosciuto).
 */
private fun copyIncoming(ctx: Context, uri: Uri): Triple<File, String, String> {
    var display: String? = null
    runCatching {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) display = c.getString(idx)
        }
    }
    val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull()
    val dir = File(ctx.cacheDir, "incoming").apply { mkdirs() }
    val safe = (display ?: "audio_condiviso")
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
    val out = File(dir, "${System.currentTimeMillis()}_$safe")
    val head = ByteArray(64)
    ctx.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().buffered().use { os ->
            val buf = ByteArray(64 * 1024)
            var first = true
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                if (first) {
                    buf.copyInto(head, 0, 0, min(n, head.size)); first = false
                }
                os.write(buf, 0, n)
            }
        }
    } ?: throw IllegalStateException("Impossibile leggere il file condiviso")
    val format = sniffFormat(head, safe, mime)
    val shownName = (display ?: safe).substringBeforeLast('.').ifBlank { "Audio" }
    AppState.addLog("Condiviso ricevuto: $display mime=$mime formato=$format " +
        "(${out.length()} byte, copiato in cache)")
    return Triple(out, shownName, format)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun EditorContent(incoming: com.davide.audiolibera.IncomingShare?, dark: Boolean,
                          onOpenAppearance: () -> Unit = {},
                          onOpenQuickPanel: () -> Unit = {},
                          showQuickHint: Boolean = false,
                          onDismissQuickHint: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var audio by remember { mutableStateOf<PcmAudio?>(null) }
    var selStart by rememberSaveable { mutableIntStateOf(0) }
    var selEnd by rememberSaveable { mutableIntStateOf(0) }
    var playhead by rememberSaveable { mutableIntStateOf(0) }
    var viewStart by rememberSaveable { mutableIntStateOf(0) }
    var viewFrames by rememberSaveable { mutableIntStateOf(0) }
    // v1.6.0: sezione condivisa con la shell (EditorFlags), così
    // Indietro e stato sopravvivono a cambi sezione/Aspetto.
    var tab by EditorFlags.tabState
    var editorTab by EditorFlags.editorTabState
    var sectionsOpen by EditorFlags.sectionsOpenState
    var loopSel by rememberSaveable { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var busyProgress by remember { mutableFloatStateOf(0f) }
    var busyJob by remember { mutableStateOf<Job?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    // Cronologia modifiche con etichette (v1.1): Annulla/Ripristina evidenti,
    // salto a uno stato, confronto Prima/Dopo.
    var history by remember { mutableStateOf<List<Pair<String, PcmAudio>>>(emptyList()) }
    var histIndex by remember { mutableIntStateOf(-1) }
    var safetyLimiter by rememberSaveable { mutableStateOf(true) }
    var waveMode by rememberSaveable { mutableStateOf(WaveMode.CURSORE) }
    var contextFrame by remember { mutableStateOf<Int?>(null) }
    var showRecord by remember { mutableStateOf(false) }
    var originLabel by remember { mutableStateOf<String?>(null) }
    // v1.4.4: stem sincronizzato VoceLibera (round-trip). Vale solo
    // per l'audio importato con STEM_ID: aprire altro lo azzera.
    var stemHandoff by remember { mutableStateOf<StemHandoff?>(null) }
    var stemOriginalFrames by remember { mutableIntStateOf(0) }
    var stemOriginalSr by remember { mutableIntStateOf(0) }
    fun clearStem() { stemHandoff = null; stemOriginalFrames = 0; stemOriginalSr = 0 }
    var pendingShare by remember {
        mutableStateOf<com.davide.audiolibera.IncomingShare?>(null) }
    var clipboard by remember { mutableStateOf<PcmAudio?>(null) }
    // v1.2.5: player condiviso col servizio media (background/notifica)
    val player = PlaybackHub.player
    var isPlaying by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        AppState.addLog("Permesso notifiche: " +
            if (granted) "concesso" else "NEGATO")
        if (granted) {
            // La notifica postata senza permesso resta nascosta:
            // ripostala subito, senza aspettare il prossimo play.
            PlaybackHub.reassertService(ctx, "permesso appena concesso")
            RecordingHub.reassert(ctx, "permesso appena concesso")
        } else {
            // toast() e' dichiarata piu' sotto: qui diretto.
            val msg = "Permesso notifiche negato: audio e " +
                "registrazione funzionano ma notifiche, schermata " +
                "di blocco e controlli cuffie/Pausa-Stop potrebbero " +
                "non vedersi. Attivalo in Impostazioni app > " +
                "AudioLibera > Notifiche"
            message = msg; AppState.addLog(msg)
        }
    }
    fun ensureNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) {
            AppState.addLog("Permesso notifiche: non concesso, lo chiedo")
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // v1.4.1: OGNI play/resume (editor, Prima/Dopo, anteprima
    // effetti, allineamento) passa da qui per il permesso. Prima
    // anteprime e allineamento non lo chiedevano mai.
    val needNotifPerm: () -> Unit = remember { { ensureNotifPermission() } }
    DisposableEffect(Unit) {
        PlaybackHub.onNeedNotificationPermission = needNotifPerm
        onDispose {
            if (PlaybackHub.onNeedNotificationPermission === needNotifPerm)
                PlaybackHub.onNeedNotificationPermission = null
        }
    }
    // v1.4.1: recorder posseduto da RecordingHub, NON dalla UI:
    // uscire dall'app non lo distrugge, rientrando lo stato si
    // risincronizza dal polling qui sotto.
    val recorder = remember { RecordingHub.recorder }
    var isRecording by remember {
        mutableStateOf(RecordingHub.sessionActive) }
    var isPausedRec by remember { mutableStateOf(recorder.paused) }
    var isStoppingRec by remember { mutableStateOf(RecordingHub.stopping) }
    var recElapsedSec by remember {
        mutableIntStateOf(recorder.recordedDurationSec.toInt()) }
    var recTick by remember { mutableIntStateOf(0) }
    var projectTick by remember { mutableIntStateOf(0) }
    var noiseProf by remember { mutableStateOf<FloatArray?>(null) }
    var lastExport by remember { mutableStateOf<File?>(null) }
    val focusRequester = remember { FocusRequester() }

    fun toast(s: String) { message = s; AppState.addLog(s) }
    fun setAudio(a: PcmAudio, keepSelection: Boolean = false) {
        audio = a
        if (!keepSelection) {
            selStart = 0; selEnd = 0; playhead = 0
            viewStart = 0; viewFrames = max(1, a.frames)
        } else {
            selStart = selStart.coerceIn(0, a.frames)
            selEnd = selEnd.coerceIn(selStart, a.frames)
            playhead = playhead.coerceIn(0, a.frames)
            viewFrames = viewFrames.coerceIn(1, max(1, a.frames))
            viewStart = viewStart.coerceIn(0, max(0, a.frames - viewFrames))
        }
    }
    fun resetHistory(a: PcmAudio, label: String) {
        history = listOf(label to a); histIndex = 0
    }
    fun pushHistory(label: String, a: PcmAudio) {
        var h = history.take(histIndex + 1) + (label to a)
        if (h.size > 25) h = h.drop(h.size - 25)
        history = h; histIndex = h.size - 1
    }
    fun runOp(label: String, block: (PcmAudio) -> PcmAudio) {
        val a = audio ?: return
        PlaybackHub.stop(ctx); isPlaying = false
        busyLabel = label; busyProgress = 0f; EditorFlags.busy = true
        busyJob = scope.launch {
            try {
                var result = withContext(Dispatchers.Default) { block(a) }
                var note = ""
                if (safetyLimiter) {
                    val (limited, peakDb) = withContext(Dispatchers.Default) {
                        safetyLimit(result, -1.0) }
                    if (peakDb > -1.0) {
                        result = limited
                        note = " · limiter sicurezza applicato (picco era " +
                            "${"%.1f".format(peakDb)} dB, ora -1 dB)"
                    }
                } else {
                    val peakDb = linToDb(peakOf(result).toDouble())
                    if (peakDb > 0) note = " · ⚠ picco ${"%.1f".format(peakDb)} dB: " +
                        "in riproduzione saturerà, applica un limiter"
                }
                pushHistory(label, result); setAudio(result, keepSelection = true)
                EditorFlags.dirty = true
                toast("$label: fatto$note")
                // Autosave
                withContext(Dispatchers.IO) {
                    runCatching { saveProject(ctx, result, "autosave") }
                }
            } catch (e: Exception) {
                toast("$label: errore ${e.message}")
            } finally {
                busyLabel = null; EditorFlags.busy = false
            }
        }
    }
    fun jumpHistory(index: Int) {
        if (index !in history.indices) return
        PlaybackHub.stop(ctx); isPlaying = false
        histIndex = index
        setAudio(history[index].second, keepSelection = true)
        AppState.addLog("Cronologia: ${history[index].first}")
        toast("Stato: ${history[index].first}")
    }
    fun undo() { if (histIndex > 0) jumpHistory(histIndex - 1) }
    fun redo() { if (histIndex < history.size - 1) jumpHistory(histIndex + 1) }
    fun seekTo(frame: Int) {
        val a = audio ?: return
        val f = frame.coerceIn(0, a.frames)
        playhead = f
        if (player.active) player.seek(f)
    }
    fun playAB(before: Boolean) {
        val idx = if (before) histIndex - 1 else histIndex
        if (idx !in history.indices) { toast("Nessuno stato precedente"); return }
        val src = history[idx].second
        val start = if (selEnd > selStart) min(selStart, src.frames) else playhead
        val end = if (selEnd > selStart) min(selEnd, src.frames) else src.frames
        if (end <= start) { toast("Niente da riprodurre in questo stato"); return }
        ensureNotifPermission(); isPlaying = true
        PlaybackHub.play(ctx, src, start, end, false,
            src.name, (if (before) "Prima: " else "Dopo: ") + history[idx].first)
        toast(if (before) "▶ Prima: ${history[idx].first}"
              else "▶ Dopo: ${history[idx].first}")
    }
    fun playRange(start: Int, end: Int, loop: Boolean) {
        val a = audio ?: return
        if (end <= start) return
        ensureNotifPermission(); isPlaying = true
        val sub = buildString {
            if (start > 0 || end < a.frames)
                append("Selezione ${fmtTime(start.toDouble()/a.sampleRate)}-" +
                    fmtTime(end.toDouble()/a.sampleRate))
            if (loop) { if (isNotEmpty()) append(" · "); append("Loop attivo") }
        }
        PlaybackHub.play(ctx, a, start, end, loop, a.name, sub)
    }
    fun togglePlay() {
        val a = audio ?: return
        when {
            player.playing -> PlaybackHub.pause()
            player.paused -> { ensureNotifPermission(); PlaybackHub.resume(ctx) }
            else -> playRange(playhead, a.frames, loopSel)
        }
    }
    // Aggiorna playhead durante la riproduzione
    // Sincronizza transport con notifica/lock screen/cuffie (v1.2.5)
    // v1.4.1: rientrando dopo l'uscita con audio in background,
    // l'editor partiva vuoto e il transport non controllava nulla
    // (togglePlay usciva su audio==null). Ripristina la sessione.
    LaunchedEffect(Unit) {
        val bg = PlaybackHub.audio
        if (incoming == null && audio == null && player.active &&
                bg != null) {
            clearStem()
            setAudio(bg); resetHistory(bg, "Riproduzione in corso")
            playhead = player.positionFrame
            AppState.addLog("Rientro: ripristinata riproduzione in " +
                "background '${bg.name}' playing=${player.playing} " +
                "paused=${player.paused}")
            toast("Riproduzione in corso ripristinata: ${bg.name}")
        }
    }
    // v1.4.1 rientro: registrazione viva in background -> riapri il
    // pannello sincronizzato (tempo/livelli/stato reali). Nessuna
    // sessione ma file orfano su disco (processo ucciso durante la
    // presa) -> recupera e salva come autosave.
    LaunchedEffect(Unit) {
        if (RecordingHub.sessionActive) {
            showRecord = true
            AppState.addLog("Rientro: registrazione in corso " +
                "ripristinata, durata=" +
                "${RecordingHub.fmtDur(recorder.recordedDurationSec)} " +
                "paused=${recorder.paused} ingresso=" +
                "${recorder.routedDevice} sorgente=${recorder.sourceUsed}")
            toast("Registrazione in corso: " +
                RecordingHub.fmtDur(recorder.recordedDurationSec) +
                if (recorder.paused) " (in pausa)" else "")
        } else {
            val orphan = withContext(Dispatchers.IO) {
                RecordingHub.checkOrphan(ctx) }
            if (orphan != null) {
                clearStem()
                setAudio(orphan)
                resetHistory(orphan, "Registrazione recuperata")
                EditorFlags.dirty = true; projectTick++
                toast("Registrazione recuperata dopo chiusura " +
                    "forzata: ${fmtTime(orphan.durationSec)}")
                scope.launch(Dispatchers.IO) {
                    runCatching { saveProject(ctx, orphan, "autosave") }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            isPlaying = player.playing; isPaused = player.paused
            EditorFlags.playing = player.playing || player.paused
            if (player.active) playhead = player.positionFrame
            // Sincronizzazione registrazione background: stato,
            // tempo, risultato dello Stop (anche da notifica con
            // editor aperto o appena rientrato), errori.
            isRecording = RecordingHub.sessionActive
            isPausedRec = recorder.paused
            isStoppingRec = RecordingHub.stopping
            EditorFlags.recording = RecordingHub.sessionActive
            val elapsed = recorder.recordedDurationSec.toInt()
            if (elapsed != recElapsedSec) recElapsedSec = elapsed
            RecordingHub.consumeFinished()?.let { fin ->
                val rec = fin.audio
                if (rec != null) {
                    clearStem()
                    setAudio(rec); resetHistory(rec, "Registrazione")
                    EditorFlags.dirty = true; projectTick++
                    toast("Registrazione salvata: " +
                        "${fmtTime(rec.durationSec)}, campioni " +
                        "saturi: ${fin.clippedSamples} " +
                        "(progetto autosave)")
                } else toast("Registrazione vuota")
            }
            RecordingHub.consumeError()?.let { message = it }
            delay(150)
        }
    }
    LaunchedEffect(isRecording, showRecord) {
        while (isRecording || showRecord) { recTick++; delay(120) }
    }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busyLabel = "Importo audio"; EditorFlags.busy = true
            scope.launch {
                try {
                    val name = displayName(ctx, uri)
                    val decoded = withContext(Dispatchers.IO) {
                        decodeAudio(ctx, uri, name) { busyProgress = it }
                    }
                    clearStem(); originLabel = null
                    setAudio(decoded); resetHistory(decoded, "Importato"); EditorFlags.dirty = false
                    val clipPct = clipPercentOf(decoded)
                    toast("Importato ${decoded.name}: ${fmtTime(decoded.durationSec)}, " +
                        "${decoded.sampleRate} Hz, ${decoded.channels} canali" +
                        if (clipPct > 0.01) ". File gia saturo: " +
                            "${"%.2f".format(clipPct)}% campioni a fondo scala: " +
                            "vedi Consigli, Ripara clipping" else "")
                    withContext(Dispatchers.IO) {
                        runCatching { saveProject(ctx, decoded, "autosave") }
                    }
                } catch (e: Exception) { toast("Import fallito: ${e.message}") }
                finally { busyLabel = null; EditorFlags.busy = false }
            }
        }
    }
    fun importShare(share: com.davide.audiolibera.IncomingShare) {
        busyLabel = "Importo audio condiviso"; EditorFlags.busy = true
        scope.launch {
            try {
                val copied = withContext(Dispatchers.IO) {
                    share.uris.map { copyIncoming(ctx, it) }
                }
                val (file, name, format) = copied.first()
                val title = share.title?.ifBlank { null } ?: name
                val decoded = withContext(Dispatchers.IO) {
                    decodeAudio(ctx, Uri.fromFile(file), title) { busyProgress = it }
                }
                originLabel = share.origin
                stemHandoff = share.stem
                stemOriginalFrames = if (share.stem != null) decoded.frames else 0
                stemOriginalSr = if (share.stem != null) decoded.sampleRate else 0
                if (share.stem != null) {
                    AppState.addLog("Stem sincronizzato caricato: " +
                        "${share.stem.stemLabel} (${share.stem.stemId}), " +
                        "progetto=${share.stem.projectToken ?: "(nessun token)"}, " +
                        "${fmtTime(decoded.durationSec)}, ${decoded.sampleRate} Hz, " +
                        "${decoded.channels} canali. Preset e rimando nella " +
                        "card sopra le schede.")
                    if (copied.size > 1) AppState.addLog(
                        "Attenzione: ${copied.size} file ricevuti con uno " +
                        "stem: il contratto stem vale per il primo, gli " +
                        "altri vanno in Progetti.")
                }
                setAudio(decoded)
                resetHistory(decoded, "Importato" +
                    (share.origin?.let { " da $it" } ?: ""))
                EditorFlags.dirty = false
                val clipPct = clipPercentOf(decoded)
                toast("Importato $title ($format)" +
                    (share.stem?.let { " · stem sincronizzato ${it.stemLabel}" }
                        ?: share.origin?.let { " da $it" } ?: "") +
                    if (clipPct > 0.01) ". File gia saturo: " +
                        "${"%.2f".format(clipPct)}% campioni a fondo scala: " +
                        "vedi Consigli, Ripara clipping" else "")
                withContext(Dispatchers.IO) {
                    runCatching { saveProject(ctx, decoded, "autosave") }
                    // Altri file condivisi: in libreria come progetti
                    for ((f, n, _) in copied.drop(1)) {
                        runCatching {
                            val extra = decodeAudio(ctx, Uri.fromFile(f), n)
                            saveProject(ctx, extra, "p" + System.currentTimeMillis())
                        }.onFailure {
                            AppState.addLog("Extra condiviso non importato: ${it.message}")
                        }
                    }
                }
                if (copied.size > 1) {
                    projectTick++
                    toast("Altri ${copied.size - 1} file salvati in Progetti")
                }
            } catch (e: Exception) {
                AppState.addLog("Import condiviso fallito: ${e.message}")
                toast("Import fallito: ${e.message}. Se è una nota vocale " +
                    ".opus e il telefono non ha il codec Opus, convertila " +
                    "prima in MP3/WAV.")
            } finally { busyLabel = null; EditorFlags.busy = false }
        }
    }
    // v1.4.4: rimanda lo stem modificato a VoceLibera con lo stesso
    // contratto (ACTION_SEND esplicito audio/wav, FileProvider+grant,
    // STEM_ID/LABEL/PROJECT_TOKEN/TITLE/meta). WAV 16 bit allo stesso
    // sample rate/canali correnti; se tagli hanno cambiato la durata
    // rispetto allo stem ricevuto viene dichiarato, non nascosto.
    fun sendStemBack() {
        val stem = stemHandoff ?: return
        val current = audio ?: return
        val installed = runCatching {
            ctx.packageManager.getPackageInfo(stem.returnPackage, 0)
        }.isSuccess
        if (!installed) {
            val msg = "VoceLibera non è installata su questo telefono: " +
                "lo stem ${stem.stemLabel} NON è stato rimandato. " +
                "Installa VoceLibera oppure esporta il WAV da Export " +
                "e reimportalo a mano nel progetto " +
                (stem.projectToken ?: "(senza token)") + "."
            AppState.addLog(msg); toast(msg); return
        }
        val durationChanged = stemOriginalFrames > 0 &&
            current.frames != stemOriginalFrames
        val srChanged = stemOriginalSr > 0 &&
            current.sampleRate != stemOriginalSr
        if (durationChanged || srChanged) {
            val msg = "Attenzione sincronizzazione: lo stem ricevuto era " +
                "${fmtTime(stemOriginalFrames.toDouble() / max(1, stemOriginalSr))} " +
                "a $stemOriginalSr Hz, ora è ${fmtTime(current.durationSec)} " +
                "a ${current.sampleRate} Hz" +
                (if (durationChanged) " (durata cambiata, probabilmente " +
                    "da tagli: in VoceLibera potrebbe non allinearsi " +
                    "più con gli altri stem)" else "") +
                ". Rimando comunque così com'è: decidi tu in VoceLibera."
            AppState.addLog(msg); toast(msg)
        }
        busyLabel = "Preparo stem per VoceLibera"; EditorFlags.busy = true
        scope.launch {
            try {
                val dir = File(ctx.cacheDir, "stem-return").apply { mkdirs() }
                val outFile = File(dir, stemReturnFileName(stem))
                withContext(Dispatchers.IO) {
                    outFile.outputStream().buffered().use { os ->
                        writeWav(current, 16, true, os)
                    }
                }
                val intent = stemReturnIntent(ctx, outFile, stem, current)
                ctx.startActivity(intent)
                AppState.addLog("Stem rimandato a VoceLibera: " +
                    "${stem.stemLabel} (${stem.stemId}), progetto=" +
                    "${stem.projectToken ?: "(nessun token)"}, " +
                    "${fmtTime(current.durationSec)}, " +
                    "${current.sampleRate} Hz, ${current.channels} canali, " +
                    "WAV 16 bit ${outFile.name} " +
                    "(${"%.1f".format(outFile.length() / 1024.0)} KB)" +
                    if (durationChanged) " · DURATA DIVERSA dall'originale"
                    else " · stessa durata dell'originale")
                toast("Stem ${stem.stemLabel} rimandato a VoceLibera" +
                    if (durationChanged) " (durata diversa: controlla " +
                        "l'allineamento)" else "")
            } catch (e: ActivityNotFoundException) {
                val msg = "VoceLibera non risponde all'invio (non " +
                    "installata o disattivata): stem NON rimandato. " +
                    "Esporta il WAV da Export e reimportalo a mano."
                AppState.addLog(msg); toast(msg)
            } catch (e: Exception) {
                val msg = "Rimando stem fallito: ${e.message}. " +
                    "Lo stem modificato è ancora qui: riprova o esporta " +
                    "il WAV da Export."
                AppState.addLog(msg); toast(msg)
            } finally {
                busyLabel = null; EditorFlags.busy = false
            }
        }
    }
    LaunchedEffect(incoming?.stamp) {
        val share = incoming ?: return@LaunchedEffect
        if (audio != null && EditorFlags.dirty) pendingShare = share
        else importShare(share)
    }
    var pendingRecord by remember { mutableStateOf<(() -> Unit)?>(null) }
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingRecord?.invoke() else toast("Permesso microfono negato")
        pendingRecord = null
    }

    val a = audio
    // Ultima sotto-sezione Editor in memoria: tornando a Editor da
    // Strumenti/Allinea/Progetti/Export si riapre dov'era.
    LaunchedEffect(tab) {
        if (audioEditorSubTabs.any { it.first == tab }) editorTab = tab
    }
    val section = audioSectionForTab(tab)
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp // desktop/TV/finestra larga: due colonne
        val editorMaxWidth = maxWidth
        Column(
            Modifier.fillMaxSize()
                .padding(PaddingValues(start = 12.dp, end = 12.dp,
                    top = insets.calculateTopPadding() + 4.dp,
                    bottom = insets.calculateBottomPadding() + 4.dp))
                .focusRequester(focusRequester).focusable()
                .onKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown || a == null) return@onKeyEvent false
                    when {
                        ev.key == Key.Spacebar -> {
                            togglePlay(); true
                        }
                        ev.isCtrlPressed && ev.key == Key.Z -> { undo(); true }
                        ev.isCtrlPressed && ev.key == Key.Y -> { redo(); true }
                        ev.isCtrlPressed && ev.key == Key.A -> {
                            selStart = 0; selEnd = a.frames; true
                        }
                        ev.key == Key.Delete && selEnd > selStart -> {
                            runOp("Elimina selezione") { deleteRange(it, selStart, selEnd) }; true
                        }
                        ev.key == Key.MoveHome -> { seekTo(0); true }
                        ev.key == Key.MoveEnd -> { seekTo(a.frames); true }
                        ev.key == Key.DirectionLeft -> {
                            seekTo(playhead - a.sampleRate * if (ev.isShiftPressed) 5 else 1); true }
                        ev.key == Key.DirectionRight -> {
                            seekTo(playhead + a.sampleRate * if (ev.isShiftPressed) 5 else 1); true }
                        ev.key == Key.L -> { loopSel = !loopSel; true }
                        ev.key == Key.LeftBracket -> {
                            selStart = playhead; if (selEnd < selStart) selEnd = selStart; true }
                        ev.key == Key.RightBracket -> {
                            selEnd = playhead; if (selStart > selEnd) selStart = selEnd; true }
                        ev.isCtrlPressed && ev.key == Key.S -> { tab = 7; true }
                        ev.isCtrlPressed && ev.key == Key.E -> { tab = 5; true }
                        ev.key == Key.Plus || ev.key == Key.Equals -> {
                            viewFrames = max(a.sampleRate / 20, viewFrames / 2); true
                        }
                        ev.key == Key.Minus -> {
                            viewFrames = min(a.frames, viewFrames * 2); true
                        }
                        else -> false
                    }
                },
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Toolbar DAW: azioni principali etichettate, Annulla/Ripristina evidenti
            // v1.2.2 (screenshot Davide): titolo "AudioLiber/a" a capo
            // per DPI/font telefono. Header compatto: titolo autosize
            // SEMPRE una riga (font ridotto in base a larghezza finestra
            // e fontScale sistema), Apri/Registra compatti 40dp.
            val fontScale = LocalDensity.current.fontScale
            val titleSp = (when {
                editorMaxWidth < 360.dp -> 17f
                editorMaxWidth < 430.dp -> 19f
                else -> 24f
            } / fontScale.coerceIn(1f, 1.3f)).sp
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.GraphicEq, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("AudioLibera", fontSize = titleSp,
                        lineHeight = titleSp, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                        color = MaterialTheme.colorScheme.onBackground)
                    // Sottotitolo solo a stato vuoto: a progetto aperto
                    // rubava spazio alla zona centrale (Davide v1.2.2).
                    if (a == null) Text("Editor audio offline",
                        fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SuiteOutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.heightIn(min = 40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(Icons.Filled.FolderOpen, "Apri file audio",
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Apri", fontSize = 13.sp, lineHeight = 16.sp,
                        maxLines = 1, softWrap = false)
                }
                SuiteOutlinedButton(onClick = { showRecord = true },
                    modifier = Modifier.heightIn(min = 40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(Icons.Filled.Mic, "Registra dal microfono",
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (isRecording)
                            (if (isPausedRec) "❚❚ " else "● ") +
                                RecordingHub.fmtDur(
                                    recElapsedSec.toDouble())
                         else "Registra",
                        fontSize = 13.sp, lineHeight = 16.sp,
                        maxLines = 1, softWrap = false)
                }
                val gearInteraction = remember {
                    androidx.compose.foundation.interaction
                        .MutableInteractionSource() }
                Surface(
                    modifier = Modifier.size(40.dp)
                        .suitePressScale(gearInteraction, small = true)
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            interactionSource = gearInteraction,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onOpenAppearance,
                            onLongClick = onOpenQuickPanel,
                            onLongClickLabel = "Apri pannello rapido",
                        ),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 4.dp) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Settings, "Impostazioni aspetto",
                            modifier = Modifier.size(22.dp))
                    }
                }
            }
            if (showQuickHint) {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme
                                .surfaceContainerHigh.copy(alpha = 0.95f))
                            .padding(start = 12.dp, end = 4.dp,
                                top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Tieni premuto l'ingranaggio: pannello rapido",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, softWrap = false)
                        SuiteIconButton(onClick = onDismissQuickHint) {
                            Icon(Icons.Filled.Close,
                                contentDescription = "Chiudi suggerimento",
                                modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            // v1.6.1 UI ibrida (approvata da Davide: la card
            // "Cosa vuoi fare?" di v1.6.0 occupava troppo schermo e
            // la waveform non si vedeva). Editor con audio = schema
            // B collassabile: barra sottile sezione/stato + Sezioni,
            // waveform massima subito sotto, transport visibile.
            // Altre sezioni / senza audio = schema A compatto: stato
            // una riga scorribile + chip piccoli scorrevoli. Header
            // una riga sopra (titolo/Apri/Registra/ingranaggio),
            // etichette intere, insets navbar nella colonna.
            val stateShort = when {
                isRecording -> "Registrazione in corso" +
                    if (isPausedRec) " (in pausa)" else ""
                busyLabel != null -> "Elaborazione: $busyLabel"
                isPlaying -> "Riproduzione in corso"
                isPaused -> "Riproduzione in pausa"
                else -> "Fermo"
            }
            val statusLine = buildString {
                append(when {
                    a == null -> "Nessun audio aperto: importa, " +
                        "registra o prova l'esempio in Editor"
                    else -> "${a.name} · ${fmtTime(a.durationSec)} · " +
                        "${a.sampleRate} Hz · " +
                        if (a.channels == 1) "mono" else "stereo"
                })
                if (a != null) append(
                    if (selEnd > selStart)
                        " · selezione " + fmtTime(
                            (selEnd - selStart).toDouble() / a.sampleRate)
                    else " · nessuna selezione")
                append(" · " + stateShort)
                if (EditorFlags.dirty)
                    append(" · modifiche non salvate in progetto")
                stemHandoff?.let {
                    append(" · stem ${it.stemLabel} da VoceLibera")
                }
            }
            val sectionChips: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    AudioSection.entries.forEach { sec ->
                        SuiteFilterChip(
                            selected = section == sec,
                            onClick = {
                                if (section != sec) {
                                    tab = audioTabForSection(sec, editorTab)
                                    AppState.addLog("Sezione: ${sec.label}")
                                }
                                // Scelta fatta: in Editor si richiude
                                // e torna la waveform piena.
                                sectionsOpen = false
                            },
                            leadingIcon = {
                                Icon(when (sec) {
                                    AudioSection.EDITOR ->
                                        Icons.Filled.ContentCut
                                    AudioSection.STRUMENTI ->
                                        Icons.Filled.LibraryMusic
                                    AudioSection.ALLINEA ->
                                        Icons.Filled.GraphicEq
                                    AudioSection.PROGETTI ->
                                        Icons.Filled.FolderOpen
                                    AudioSection.EXPORT ->
                                        Icons.Filled.Save
                                }, contentDescription = null,
                                    modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(sec.label, fontSize = 13.sp,
                                    lineHeight = 16.sp, maxLines = 1,
                                    softWrap = false)
                            })
                    }
                }
            }
            if (audioUsesCollapsibleBar(section, a != null)) {
                // Schema B: barra sottile, sezioni chiuse di default.
                Surface(shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor =
                        MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 12.dp, end = 6.dp,
                            top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(section.label, fontSize = 14.sp,
                            lineHeight = 17.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, softWrap = false)
                        Text("· ${a!!.name} · $stateShort" +
                            if (EditorFlags.dirty) " · non salvato" else "",
                            fontSize = 13.sp, lineHeight = 16.sp,
                            maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        SuiteOutlinedButton(
                            onClick = { sectionsOpen = !sectionsOpen },
                            modifier = Modifier.heightIn(min = 40.dp),
                            contentPadding = PaddingValues(
                                horizontal = 10.dp, vertical = 4.dp)) {
                            Text("Sezioni", fontSize = 13.sp,
                                lineHeight = 16.sp, maxLines = 1,
                                softWrap = false)
                            Icon(if (sectionsOpen)
                                    Icons.Filled.ExpandLess
                                 else Icons.Filled.ExpandMore,
                                contentDescription = if (sectionsOpen)
                                    "Chiudi sezioni" else "Apri sezioni",
                                modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (sectionsOpen) {
                    // Aperta sopra la waveform: stato completo una
                    // riga scorribile, chip piccoli, descrizione.
                    Text(statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState()))
                    sectionChips()
                    Text(audioSectionHint(section),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState()))
                }
            } else {
                // Schema A compatto: stato una riga + chip piccoli
                // scorrevoli + descrizione una riga, sempre visibili.
                Text(statusLine,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState()))
                sectionChips()
                Text(audioSectionHint(section),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState()))
            }
            // Annulla/Ripristina + Prima/Dopo + limiter: v1.6.1
            // stanno SOTTO la waveform (prima spingevano l'onda fuori
            // schermo, screenshot Davide); funzioni e etichette
            // invariate, sempre raggiungibili scorrendo di poco.
            val historyRow: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Annulla / Ripristina grandi, con nome modifica + Prima/Dopo
            // (nascosti nello stato vuoto: niente pulsanti disabilitati confusi)
            if (a != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SuiteButton(onClick = { undo() }, enabled = histIndex > 0,
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(Icons.Filled.Undo, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (histIndex > 0) "Annulla: ${history[histIndex].first}"
                         else "Annulla", fontSize = 13.sp, lineHeight = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SuiteButton(onClick = { redo() }, enabled = histIndex < history.size - 1,
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(Icons.Filled.Redo, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (histIndex < history.size - 1)
                        "Ripristina: ${history[histIndex + 1].first}" else "Ripristina",
                        fontSize = 13.sp, lineHeight = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (a != null && histIndex > 0) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Confronta:", style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.CenterVertically))
                    SuiteOutlinedButton(onClick = { playAB(true) },
                        modifier = Modifier.heightIn(min = 36.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("▶ Prima", fontSize = 13.sp, maxLines = 1)
                    }
                    SuiteOutlinedButton(onClick = { playAB(false) },
                        modifier = Modifier.heightIn(min = 36.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("▶ Dopo", fontSize = 13.sp, maxLines = 1)
                    }
                    SuiteFilterChip(selected = safetyLimiter,
                        onClick = { safetyLimiter = !safetyLimiter },
                        label = { Text("Limiter sicurezza -1 dB",
                            maxLines = 2) })
                }
            }
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
            busyLabel?.let { label ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(
                        progress = { busyProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth())
                    SuiteOutlinedButton(onClick = {
                        busyJob?.cancel(); busyLabel = null; EditorFlags.busy = false
                        toast("Operazione annullata")
                    }) { Text("Annulla operazione", maxLines = 2) }
                }
            }
            pendingShare?.let { share ->
                AlertDialog(
                    onDismissRequest = { pendingShare = null },
                    title = { Text("Audio condiviso ricevuto") },
                    text = { Text("Hai un progetto aperto con modifiche non " +
                        "salvate. Come vuoi procedere con l'audio condiviso" +
                        (share.origin?.let { " da $it" } ?: "") + "?") },
                    confirmButton = {
                        SuiteTextButton(onClick = {
                            val current = audio
                            pendingShare = null
                            if (current != null) scope.launch(Dispatchers.IO) {
                                runCatching { saveProject(ctx, current,
                                    "p" + System.currentTimeMillis()) }
                                withContext(Dispatchers.Main) { projectTick++ }
                            }
                            importShare(share)
                        }) { Text("Salva attuale e apri nuovo") }
                    },
                    dismissButton = {
                        Row {
                            SuiteTextButton(onClick = {
                                pendingShare = null; importShare(share)
                            }) { Text("Sostituisci") }
                            SuiteTextButton(onClick = { pendingShare = null }) {
                                Text("Annulla")
                            }
                        }
                    },
                )
            }
            if (showRecord) {
                AlertDialog(
                    // Chiudibile anche registrando: la presa continua
                    // in background, controlli in notifica.
                    onDismissRequest = { showRecord = false },
                    title = { Text("Registra dal microfono") },
                    text = {
            RecordButton(
                isRecording = isRecording, recorder = recorder, recTick = recTick,
                isPaused = isPausedRec, isStopping = isStoppingRec,
                elapsedSec = recElapsedSec,
                pauseReason = RecordingHub.pauseReason,
                onPause = { RecordingHub.pause("editor") },
                onResume = { RecordingHub.resume("editor") },
                onStart = { cfg, monitorOnly ->
                    val start = {
                        if (monitorOnly) {
                            // Prova livello: solo UI, niente FGS.
                            if (recorder.start(ctx, cfg, true)) {
                                AppState.addLog("Prova livello: ingresso " +
                                    "${recorder.routedDevice}; formato " +
                                    "${recorder.formatUsed}; sorgente " +
                                    recorder.sourceUsed)
                                toast("Ingresso: ${recorder.routedDevice} · " +
                                    recorder.formatUsed)
                            } else toast("Microfono non avviabile: " +
                                "controlla permesso e dispositivo scelto")
                        } else {
                            // Registrazione vera: prima il servizio
                            // foreground microphone, poi il microfono
                            // (RecordingHub). Notifiche chieste ora,
                            // cosi' Pausa/Stop si vedono in background.
                            ensureNotifPermission()
                            if (RecordingHub.start(ctx, cfg)) {
                                isRecording = true
                                EditorFlags.recording = true
                                toast("Registrazione avviata: continua " +
                                    "anche uscendo dall'app, controlli " +
                                    "in notifica")
                            } else toast(RecordingHub.consumeError()
                                ?: "Registrazione non avviata")
                        }
                    }
                    if (ContextCompat.checkSelfPermission(ctx,
                            Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED) start()
                    else { pendingRecord = start
                        micPermission.launch(Manifest.permission.RECORD_AUDIO) }
                },
                onSafety = { safety ->
                    clearStem(); originLabel = null
                    setAudio(safety); resetHistory(safety, "Traccia sicurezza")
                    EditorFlags.dirty = true; showRecord = false
                    toast("Traccia di sicurezza caricata: normalizzala a -1 dB dai Consigli")
                },
                onStop = {
                    // Stop asincrono con salvataggio progetto: il
                    // risultato arriva dal polling (consumeFinished)
                    // e carica l'editor. Stesso percorso dello Stop
                    // in notifica.
                    RecordingHub.requestStop(ctx, "editor")
                    toast("Salvataggio registrazione…")
                },
            )
                    },
                    confirmButton = {
                        SuiteTextButton(onClick = { showRecord = false }) {
                            Text(if (isRecording)
                                "Chiudi (continua in background)"
                                else "Chiudi") }
                    },
                )
            }
            if (a == null && section != AudioSection.EDITOR) {
                // Sezione senza audio: stato onesto e prossimo passo,
                // mai schermata vuota o pulsanti morti.
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("${section.label}: serve un audio aperto",
                            style = MaterialTheme.typography.titleLarge)
                        Text("Importa un file o registra dal microfono: " +
                            "poi questa sezione lavora su quell'audio. " +
                            "Niente è andato perso, non c'era ancora " +
                            "nessun progetto aperto.",
                            style = MaterialTheme.typography.bodyMedium)
                        SuiteButton(onClick = {
                            picker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.FolderOpen, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Importa un file audio", maxLines = 2)
                        }
                        SuiteButton(onClick = { showRecord = true },
                            modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Mic, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Registra dal microfono", maxLines = 2)
                        }
                        SuiteOutlinedButton(onClick = {
                            tab = audioTabForSection(
                                AudioSection.EDITOR, editorTab) },
                            modifier = Modifier.fillMaxWidth()) {
                            Text("Vai a Editor", maxLines = 1,
                                softWrap = false)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            } else if (a == null) {
                // Stato vuoto utile: niente cerchi enormi, azioni e recenti.
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("Inizia a modificare", style = MaterialTheme.typography.titleLarge)
                        Text("Importa un file WAV/MP3/FLAC/M4A/AAC/OGG, registra dal " +
                            "microfono, oppure prova con l'esempio. Tutto resta sul " +
                            "telefono, offline e gratuito.",
                            style = MaterialTheme.typography.bodyMedium)
                        SuiteButton(onClick = { picker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.FolderOpen, null); Spacer(Modifier.width(6.dp))
                            Text("Importa un file audio", maxLines = 2)
                        }
                        SuiteButton(onClick = { showRecord = true },
                            modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Mic, null); Spacer(Modifier.width(6.dp))
                            Text("Registra dal microfono", maxLines = 2)
                        }
                        SuiteOutlinedButton(onClick = {
                            val demo = demoAudio()
                            clearStem(); originLabel = null
                            setAudio(demo); resetHistory(demo, "Esempio")
                            EditorFlags.dirty = true
                            toast("Esempio caricato: ha rumore, silenzi e saturazione da correggere")
                        }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Science, null); Spacer(Modifier.width(6.dp))
                            Text("Prova con un esempio", maxLines = 2)
                        }
                        Text("Come funziona: tocca la waveform per spostare il cursore, " +
                            "trascina in modalità Selezione per selezionare, applica un " +
                            "effetto e confronta Prima/Dopo. Annulla e Ripristina sono " +
                            "sempre in alto.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    val projects = remember(projectTick) { listProjects(ctx) }
                    if (projects.isNotEmpty()) {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Text("Progetti recenti", style = MaterialTheme.typography.titleLarge)
                            projects.take(8).forEach { proj ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(proj.name, style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2)
                                        Text("${fmtTime(proj.frames.toDouble() / proj.sampleRate)} · " +
                                            "${proj.sampleRate} Hz",
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    SuiteButton(onClick = {
                                        scope.launch {
                                            val loaded = withContext(Dispatchers.IO) {
                                                loadProject(proj.dir) }
                                            if (loaded != null) {
                                                clearStem(); originLabel = null
                                                setAudio(loaded)
                                                resetHistory(loaded, "Progetto aperto")
                                                EditorFlags.dirty = false
                                                toast("Progetto aperto: ${loaded.name}")
                                            }
                                        }
                                    }) { Text("Apri", maxLines = 2) }
                                }
                            }
                        }
                    }
                    // Fine scroll: spazio trasparente fine scroll pulita
                    // (v1.2.2: gear in header, nessun overlay).
                    Spacer(Modifier.height(16.dp))
                }
            }
            if (a != null) {
                val clipZones = remember(a) { detectClipZones(a) }
                val waveformCard: @Composable () -> Unit = {
                    // v1.6.1: waveform per prima nella card, massima
                    // subito sotto la barra sottile; nome/durata/Hz
                    // stanno nella barra (B) o nella riga di stato (A),
                    // niente duplicati sopra l'onda.
                    GlassCard(Modifier.fillMaxWidth()) {
                        Box {
                            WaveformPanel(
                                audio = a, viewStart = viewStart, viewFrames = viewFrames,
                                selStart = selStart, selEnd = selEnd, playhead = playhead,
                                clipZones = clipZones, dark = dark, mode = waveMode,
                                onViewChange = { s, f -> viewStart = s; viewFrames = f },
                                onSeek = { seekTo(it) },
                                onSelectionChange = { s, e -> selStart = s; selEnd = e },
                                onContextMenu = { contextFrame = it },
                            )
                            DropdownMenu(expanded = contextFrame != null,
                                onDismissRequest = { contextFrame = null }) {
                                val cf = contextFrame ?: 0
                                DropdownMenuItem(
                                    text = { Text("Riproduci da ${fmtTime(cf.toDouble() / a.sampleRate)}") },
                                    onClick = { contextFrame = null; seekTo(cf)
                                        playRange(cf, a.frames, false) })
                                DropdownMenuItem(
                                    text = { Text("Cursore qui") },
                                    onClick = { contextFrame = null; seekTo(cf) })
                                DropdownMenuItem(
                                    text = { Text("Seleziona tutto") },
                                    onClick = { contextFrame = null
                                        selStart = 0; selEnd = a.frames })
                                DropdownMenuItem(
                                    text = { Text("Zoom su questo punto") },
                                    onClick = { contextFrame = null
                                        viewFrames = max(a.sampleRate / 2, viewFrames / 4)
                                        viewStart = (cf - viewFrames / 2)
                                            .coerceIn(0, max(0, a.frames - viewFrames)) })
                            }
                        }
                        Minimap(a, viewStart, viewFrames, selStart, selEnd, playhead,
                            onViewChange = { s, f -> viewStart = s; viewFrames = f })
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            SuiteFilterChip(selected = waveMode == WaveMode.CURSORE,
                                onClick = { waveMode = WaveMode.CURSORE },
                                label = { Icon(Icons.Filled.TouchApp, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cursore", maxLines = 2) })
                            SuiteFilterChip(selected = waveMode == WaveMode.SELEZIONE,
                                onClick = { waveMode = WaveMode.SELEZIONE },
                                label = { Icon(Icons.Filled.SelectAll, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Selezione", maxLines = 2) })
                        }
                        Text(if (waveMode == WaveMode.CURSORE)
                            "Tocca o trascina l'onda: il cursore si sposta subito, anche in riproduzione. Scorri la pagina fuori dall'onda."
                            else "Trascina sull'onda per selezionare; tocco breve = cursore. Scorri la pagina fuori dall'onda.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Zoom:", style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.align(Alignment.CenterVertically))
                            SuiteOutlinedButton(onClick = {
                                viewFrames = min(a.frames, viewFrames * 2)
                                viewStart = viewStart.coerceIn(0, max(0, a.frames - viewFrames))
                            }) { Icon(Icons.Filled.ZoomOut, null)
                                Text(" −", maxLines = 2) }
                            SuiteOutlinedButton(onClick = {
                                viewFrames = max(a.sampleRate / 20, viewFrames / 2)
                                viewStart = (playhead - viewFrames / 2)
                                    .coerceIn(0, max(0, a.frames - viewFrames))
                            }) { Icon(Icons.Filled.ZoomIn, null)
                                Text(" +", maxLines = 2) }
                            Text("Pinch con due dita sull'onda per zoomare",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SuiteOutlinedButton(onClick = {
                                viewStart = 0; viewFrames = max(1, a.frames)
                            }) {
                                Text("Zoom tutto", maxLines = 2)
                            }
                            SuiteOutlinedButton(onClick = {
                                if (selEnd > selStart) {
                                    viewStart = selStart; viewFrames = selEnd - selStart
                                }
                            }, enabled = selEnd > selStart) {
                                Text("Zoom selezione", maxLines = 2)
                            }
                            SuiteOutlinedButton(onClick = {
                                selStart = 0; selEnd = a.frames
                            }) {
                                Text("Seleziona tutto", maxLines = 2)
                            }
                        }
                        SelectionFields(a, selStart, selEnd, playhead) { s, e ->
                            selStart = s; selEnd = e
                        }
                        if (clipZones.isNotEmpty()) {
                            Text("⚠ ${clipZones.size} zone con clipping (rosse sull'onda). " +
                                "Vai in Consigli o Silenzi → Ripara clipping.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                val panel: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stemHandoff?.let { stem ->
                            StemCard(a, stem, stemOriginalFrames, stemOriginalSr,
                                onPreview = { label, transform ->
                                    scope.launch(Dispatchers.Default) {
                                        previewSelection(ctx, a, selStart, selEnd,
                                            safetyLimiter, transform, player,
                                            { isPlaying = it },
                                            { info -> scope.launch(Dispatchers.Main) {
                                                toast("Anteprima $label: $info") } })
                                    }
                                },
                                onApplyPreset = {
                                    runOp("Migliora strumento (${stem.stemLabel})") { audio ->
                                        val res = enhanceStem(audio, stem.stemId)
                                        res.report.notes.forEach {
                                            AppState.addLog("Preset stem: $it") }
                                        AppState.addLog("Preset stem applicato: " +
                                            "picco ${"%.1f".format(res.report.peakBeforeDb)}" +
                                            " -> ${"%.1f".format(res.report.peakAfterDb)} dB, " +
                                            "RMS ${"%.1f".format(res.report.rmsBeforeDb)}" +
                                            " -> ${"%.1f".format(res.report.rmsAfterDb)} dB. " +
                                            "Annullabile con Annulla in alto.")
                                        res.audio
                                    }
                                },
                                onSendBack = { sendStemBack() })
                        }
                        // v1.6.0: dentro Editor restano le sue
                        // sotto-sezioni esistenti (indicatore SuiteMotion,
                        // etichette intere); Strumenti/Allinea/Progetti/
                        // Export sono già scelti in testa, niente doppia
                        // barra. Una sezione alla volta sotto l'onda.
                        if (section == AudioSection.EDITOR) {
                            val subIndex = audioEditorSubTabs
                                .indexOfFirst { it.first == tab }
                                .coerceAtLeast(0)
                            SuiteChipTabBar(
                                labels = audioEditorSubTabs.map { it.second },
                                selectedIndex = subIndex,
                                onSelect = { idx ->
                                    tab = audioEditorSubTabs[idx].first },
                            )
                        }
                        // Transizione solo del pannello sezione:
                        // waveform, playhead e transport fuori, mai
                        // animati durante riproduzione/registrazione.
                        SuiteScreenTransition(screenKey = tab, fillSize = false) {
                        when (tab) {
                            0 -> ConsigliPanel(a, selStart, selEnd, originLabel,
                                onOp = { label, block -> runOp(label, block) },
                                onGoTab = { tab = it },
                                onSeekSelect = { s2, e2 -> selStart = s2; selEnd = e2
                                    seekTo(s2)
                                    viewStart = max(0, s2 - a.sampleRate / 2)
                                    viewFrames = min(a.frames, (e2 - s2) + a.sampleRate) })
                            1 -> EditPanel(a, selStart, selEnd, clipboard != null,
                                onOp = { label, block -> runOp(label, block) },
                                onCopy = {
                                    clipboard = sliceAudio(a, selStart, selEnd)
                                    toast("Selezione copiata (${fmtTime((selEnd - selStart).toDouble() / a.sampleRate)})")
                                },
                                onCut = {
                                    clipboard = sliceAudio(a, selStart, selEnd)
                                    runOp("Taglia") { deleteRange(it, selStart, selEnd) }
                                },
                                onPaste = {
                                    val clip = clipboard
                                    if (clip != null) runOp("Incolla") {
                                        insertAudio(it, playhead, clip)
                                    }
                                })
                            2 -> EffectsPanel(a, selStart, selEnd,
                                onOp = { label, block -> runOp(label, block) },
                                onPreview = { label, transform ->
                                    scope.launch(Dispatchers.Default) {
                                        previewSelection(ctx, a, selStart, selEnd,
                                            safetyLimiter, transform, player,
                                            { isPlaying = it },
                                            { info -> scope.launch(Dispatchers.Main) {
                                                toast("Anteprima $label: $info") } })
                                    }
                                })
                            3 -> SilenceNoisePanel(a, selStart, selEnd, noiseProf,
                                onProfile = { noiseProf = it; toast("Profilo rumore acquisito dalla selezione") },
                                onOp = { label, block -> runOp(label, block) },
                                onSeekSelect = { s, e -> selStart = s; selEnd = e; playhead = s
                                    viewStart = max(0, s - a.sampleRate / 2)
                                    viewFrames = min(a.frames, (e - s) + a.sampleRate) },
                                onPreview = { label, transform ->
                                    scope.launch(Dispatchers.Default) {
                                        previewSelection(ctx, a, selStart, selEnd,
                                            safetyLimiter, transform, player,
                                            { isPlaying = it },
                                            { info -> scope.launch(Dispatchers.Main) {
                                                toast("Anteprima $label: $info") } })
                                    }
                                })
                            4 -> AnalysisPanel(a, selStart, selEnd)
                            5 -> ExportPanel(a, lastExport, stemHandoff,
                                onExported = { file, msg -> lastExport = file; toast(msg) },
                                onBusy = { label, progress ->
                                    busyLabel = label; busyProgress = progress
                                    EditorFlags.busy = label != null
                                })
                            6 -> HistoryPanel(history, histIndex,
                                onJump = { jumpHistory(it) },
                                onAB = { playAB(it) })
                            8 -> AlignPanel(a, originLabel,
                                onToast = { toast(it) },
                                onBusy = { label, progress ->
                                    busyLabel = label; busyProgress = progress
                                    EditorFlags.busy = label != null
                                },
                                onOpenInEditor = { mix ->
                                    clearStem()
                                    setAudio(mix); resetHistory(mix, "Mix allineato")
                                    EditorFlags.dirty = true; tab = 0
                                    toast("Mix aperto nell'editor")
                                })
                            9 -> StrumentiPanel(a, selStart, selEnd,
                                onOp = { label, block -> runOp(label, block) },
                                onPreview = { label, transform ->
                                    scope.launch(Dispatchers.Default) {
                                        previewSelection(ctx, a, selStart, selEnd,
                                            safetyLimiter, transform, player,
                                            { isPlaying = it },
                                            { info -> scope.launch(Dispatchers.Main) {
                                                toast("Anteprima $label: $info") } })
                                    }
                                },
                                onToast = { toast(it) })
                            else -> ProjectsPanel(a, projectTick,
                                onSaved = { projectTick++; EditorFlags.dirty = false
                                    toast("Progetto salvato") },
                                onOpen = { loaded -> clearStem(); originLabel = null; setAudio(loaded); resetHistory(loaded, "Progetto aperto")
                                    EditorFlags.dirty = false; toast("Progetto aperto: ${loaded.name}") },
                                onChanged = { projectTick++ })
                        }
                        }
                    }
                }
                if (wide) {
                    // Desktop/TV/finestra larga: onda a sinistra, pannelli a
                    // destra, entrambe le colonne scorrono fino in fondo.
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1.3f)
                            .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            waveformCard()
                            historyRow()
                            Spacer(Modifier.height(16.dp))
                        }
                        Column(Modifier.weight(1f)
                            .verticalScroll(rememberScrollState())) {
                            panel()
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                } else {
                    // v1.2.1 (screenshot Davide): prima la card waveform era
                    // fissa fuori dallo scroll e schiacciava pannello e
                    // controlli in fondo, compenetrandoli. Ora TUTTO
                    // l'editor scorre in un unico scroll verticale; il
                    // padding trasparente finale (16dp) fa arrivare
                    // l'ultimo controllo sopra il transport (gear in header).
                    Column(Modifier.weight(1f)
                        .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        waveformCard()
                        historyRow()
                        panel()
                        Spacer(Modifier.height(16.dp))
                    }
                }
                // Transport compatto v1.2.2 (Davide: più piccolo, la zona
                // centrale opzioni si vedeva poco): 3 righe efficienti
                // 40+44+40dp, touch target >=40dp, niente gear overlay (in header).
                Surface(shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            SuiteIconButton(onClick = { seekTo(0) },
                                modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.SkipPrevious, "Vai a inizio",
                                    modifier = Modifier.size(20.dp)) }
                            SuiteButton(onClick = { togglePlay() }, modifier = Modifier.heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                Icon(if (isPlaying) Icons.Filled.Pause
                                     else Icons.Filled.PlayArrow, null,
                                    modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(when { isPlaying -> "Pausa"
                                            isPaused -> "Riprendi"
                                            else -> "Play" },
                                    fontSize = 14.sp, maxLines = 1, softWrap = false)
                            }
                            SuiteOutlinedButton(onClick = {
                                PlaybackHub.stop(ctx); isPlaying = false
                                seekTo(selStart)
                            }, modifier = Modifier.heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                Icon(Icons.Filled.Stop, null,
                                    modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Stop", fontSize = 13.sp, maxLines = 1, softWrap = false) }
                            SuiteIconButton(onClick = { seekTo(a.frames) },
                                modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.SkipNext, "Vai a fine",
                                    modifier = Modifier.size(20.dp)) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${fmtTime(playhead.toDouble() / a.sampleRate)} / " +
                                fmtTime(a.durationSec),
                                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, softWrap = false,
                                modifier = Modifier.align(Alignment.CenterVertically))
                            var gotoText by remember(playhead) {
                                mutableStateOf("%.3f".format(
                                    playhead.toDouble() / a.sampleRate)) }
                            OutlinedTextField(gotoText,
                                { gotoText = it.filter { c -> c.isDigit() || c == '.' || c == ':' } },
                                label = { Text("Vai a (s)", fontSize = 11.sp, maxLines = 1) },
                                textStyle = MaterialTheme.typography.bodyMedium
                                    .copy(fontSize = 13.sp),
                                modifier = Modifier.width(104.dp).heightIn(min = 44.dp),
                                singleLine = true)
                            SuiteButton(onClick = {
                                val sec = gotoText.toDoubleOrNull()
                                if (sec != null) seekTo((sec * a.sampleRate).roundToInt())
                            }, modifier = Modifier.heightIn(min = 40.dp)
                                .align(Alignment.CenterVertically),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                Text("Vai", fontSize = 13.sp, maxLines = 1, softWrap = false) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            SuiteOutlinedButton(onClick = { playRange(selStart, selEnd, loopSel) },
                                enabled = selEnd > selStart,
                                modifier = Modifier.heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                Text("▶ Selezione", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                            SuiteFilterChip(selected = loopSel, onClick = { loopSel = !loopSel; PlaybackHub.setLoop(loopSel) },
                                modifier = Modifier.heightIn(min = 40.dp),
                                label = { Icon(Icons.Filled.Repeat, null,
                                        modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Loop", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                            SuiteOutlinedButton(onClick = { seekTo(selStart) },
                                enabled = selEnd > selStart,
                                modifier = Modifier.heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                Text("Inizio sel.", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                            SuiteOutlinedButton(onClick = { seekTo(selEnd) },
                                enabled = selEnd > selStart,
                                modifier = Modifier.heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                Text("Fine sel.", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }
        }
    }
    // v1.2.5: uscire dall'app NON ferma la riproduzione (notifica media)
}

/** Esempio sintetico: silenzio+rumore, melodia con saturazione, pausa. */
private fun demoAudio(): PcmAudio {
    val sr = 48000; val frames = sr * 7
    val rnd = kotlin.random.Random(7)
    val data = FloatArray(frames)
    val notes = doubleArrayOf(220.0, 261.63, 329.63, 440.0, 392.0, 329.63)
    for (i in 0 until frames) {
        val t = i.toDouble() / sr
        var v = (rnd.nextDouble() * 2 - 1) * 0.012 // rumore di fondo
        if (t in 1.0..5.5) {
            val idx = min(notes.size - 1, ((t - 1.0) / 0.75).toInt())
            val f = notes[idx]
            val env = min(1.0, (t - 1.0) * 8) * min(1.0, (5.5 - t) * 4)
            var tone = 0.45 * kotlin.math.sin(2 * Math.PI * f * t) +
                0.18 * kotlin.math.sin(4 * Math.PI * f * t) +
                0.07 * kotlin.math.sin(6 * Math.PI * f * t)
            if (t in 3.2..4.2) tone *= 2.6 // tratto saturato da riparare
            v += tone * env
        }
        data[i] = v.toFloat().coerceIn(-1f, 1f)
    }
    return PcmAudio("Esempio (rumore + saturazione)", sr, 1, data)
}

private fun sliceAudio(a: PcmAudio, start: Int, end: Int): PcmAudio {
    val s = start.coerceIn(0, a.frames); val e = end.coerceIn(s, a.frames)
    return PcmAudio(a.name + " (selezione)", a.sampleRate, a.channels,
        a.data.copyOfRange(s * a.channels, e * a.channels))
}
private fun deleteRange(a: PcmAudio, start: Int, end: Int): PcmAudio {
    val s = start.coerceIn(0, a.frames); val e = end.coerceIn(s, a.frames)
    val out = FloatArray(a.data.size - (e - s) * a.channels)
    System.arraycopy(a.data, 0, out, 0, s * a.channels)
    System.arraycopy(a.data, e * a.channels, out, s * a.channels,
        a.data.size - e * a.channels)
    return a.copy(data = out)
}
private fun insertAudio(a: PcmAudio, atFrame: Int, clip: PcmAudio): PcmAudio {
    val converted = convertAudio(clip, a.sampleRate, a.channels)
    val at = atFrame.coerceIn(0, a.frames)
    val out = FloatArray(a.data.size + converted.data.size)
    System.arraycopy(a.data, 0, out, 0, at * a.channels)
    System.arraycopy(converted.data, 0, out, at * a.channels, converted.data.size)
    System.arraycopy(a.data, at * a.channels, out,
        at * a.channels + converted.data.size, a.data.size - at * a.channels)
    return a.copy(data = out)
}
private fun previewSelection(ctx: Context, a: PcmAudio, selStart: Int, selEnd: Int,
                             safety: Boolean,
                             transform: (PcmAudio) -> PcmAudio,
                             player: com.davide.audiolibera.audio.PcmPlayer,
                             onPlaying: (Boolean) -> Unit,
                             onInfo: (String) -> Unit = {}) {
    // FIX v1.1: v1.0 applicava la trasformazione alla slice con gli indici
    // originali della selezione: effetto assente o sulla zona sbagliata.
    // Ora: stessa catena di "Applica" sul file intero, poi si ascolta la
    // selezione del risultato. Anteprima = risultato, garantito.
    var processed = transform(a)
    val peakDb = linToDb(peakOf(processed).toDouble())
    val clipPct = clipPercentOf(processed)
    if (safety) processed = safetyLimit(processed, -1.0).first
    onInfo("picco previsto ${"%.1f".format(peakDb)} dB" +
        if (clipPct > 0.001) ", ${"%.2f".format(clipPct)}% campioni saturi" +
            if (safety) " (limiter sicurezza attivo)" else " ⚠ saturerà" else "")
    val seg = if (selEnd > selStart && processed.frames == a.frames)
        sliceAudio(processed, selStart, selEnd) else processed
    onPlaying(true)
    // v1.2.5: anteprima effetti nella stessa notifica media
    PlaybackHub.play(ctx, seg, 0, seg.frames, false,
        seg.name, "Anteprima effetto")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionFields(a: PcmAudio, selStart: Int, selEnd: Int, playhead: Int,
                            onChange: (Int, Int) -> Unit) {
    var startMs by remember(selStart) {
        mutableStateOf((selStart * 1000L / a.sampleRate).toString()) }
    var endMs by remember(selEnd) {
        mutableStateOf((selEnd * 1000L / a.sampleRate).toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Cursore ${fmtTime(playhead.toDouble() / a.sampleRate)} · " +
            "Selezione ${fmtTime(selStart.toDouble() / a.sampleRate)} → " +
            "${fmtTime(selEnd.toDouble() / a.sampleRate)} " +
            "(${fmtTime((selEnd - selStart).toDouble() / a.sampleRate)})",
            style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(startMs, { startMs = it.filter { c -> c.isDigit() } },
                label = { Text("Inizio ms") }, modifier = Modifier.width(130.dp),
                singleLine = true)
            OutlinedTextField(endMs, { endMs = it.filter { c -> c.isDigit() } },
                label = { Text("Fine ms") }, modifier = Modifier.width(130.dp),
                singleLine = true)
            SuiteButton(onClick = {
                val s = ((startMs.toLongOrNull() ?: 0) * a.sampleRate / 1000).toInt()
                val e = ((endMs.toLongOrNull() ?: 0) * a.sampleRate / 1000).toInt()
                onChange(s.coerceIn(0, a.frames), e.coerceIn(0, a.frames))
            }) { Text("Applica", maxLines = 2) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = { onChange(playhead, max(playhead, selEnd)) }) {
                Text("Inizio = cursore", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = { onChange(min(selStart, playhead), playhead) }) {
                Text("Fine = cursore", maxLines = 2)
            }
        }
    }
}

@Composable
private fun LevelMeter(recorder: MicRecorder, tick: Int) {
    // Scala -60..0 dBFS, zone verde/gialla/rossa, zona consigliata -12..-6,
    // picco istantaneo, RMS, peak-hold, CLIP latch.
    val level = recorder.levelDb
    val rms = recorder.rmsDb
    val hold = recorder.peakHoldDb
    fun frac(db: Double) = ((db + 60) / 60).coerceIn(0.0, 1.0).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0E18))) {
            // zona consigliata -12..-6
            Box(Modifier.fillMaxWidth().height(26.dp)) {
                Box(Modifier.padding(start = 0.dp).fillMaxWidth(frac(-6.0))
                    .height(26.dp).background(Color(0xFF14351F)))
                Box(Modifier.fillMaxWidth(frac(-12.0)).height(26.dp)
                    .background(Color(0xFF0A0E18)))
            }
            Box(Modifier.fillMaxWidth(frac(rms)).height(26.dp)
                .background(Color(0xFF2E7D32)))
            Box(Modifier.fillMaxWidth(frac(level)).height(26.dp)
                .background(when {
                    level > -3 -> Color(0xFFFF5252)
                    level > -12 -> Color(0xFFFFC107)
                    else -> Color(0xFF3DDC84)
                }.copy(alpha = 0.85f)))
            // peak-hold
            Box(Modifier.fillMaxWidth(frac(hold)).height(26.dp)) {
                Box(Modifier.align(Alignment.CenterEnd).width(3.dp).height(26.dp)
                    .background(Color.White))
            }
            Text(" ${"%.1f".format(level)} dB · RMS ${"%.1f".format(rms)} · " +
                "hold ${"%.1f".format(hold)}",
                color = Color.White, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("-60", "-40", "-24", "-12", "-6", "0 dB").forEach {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Zona consigliata: picchi tra -12 e -6 dB (fascia verde scuro).",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun RecordButton(isRecording: Boolean, recorder: MicRecorder, recTick: Int,
                         onStart: (RecorderConfig, Boolean) -> Unit,
                         onStop: () -> Unit,
                         onSafety: (PcmAudio) -> Unit = {},
                         isPaused: Boolean = false,
                         isStopping: Boolean = false,
                         elapsedSec: Int = 0,
                         pauseReason: String = "",
                         onPause: () -> Unit = {},
                         onResume: () -> Unit = {},
                         modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var devices by remember { mutableStateOf(listInputDevices(ctx)) }
    var deviceId by rememberSaveable { mutableStateOf<Int?>(null) }
    var sr by rememberSaveable { mutableIntStateOf(48000) }
    var channels by rememberSaveable { mutableIntStateOf(1) }
    var systemAgc by rememberSaveable { mutableStateOf(false) }
    var gainDb by rememberSaveable { mutableFloatStateOf(0f) }
    var gainMode by rememberSaveable { mutableStateOf(GainMode.CONSIGLIATA) }
    var maxQuality by rememberSaveable { mutableStateOf(true) }
    var vibrate by rememberSaveable { mutableStateOf(true) }
    var peakProtection by rememberSaveable { mutableStateOf(true) }
    var peakThreshold by rememberSaveable { mutableFloatStateOf(-3f) }
    var safetyTrack by rememberSaveable { mutableStateOf(true) }
    var monitoring by remember { mutableStateOf(false) }
    // Avviando la registrazione vera la prova livello si ferma nel
    // hub: allinea l'etichetta locale, niente "Ferma prova" fantasma.
    LaunchedEffect(isRecording) { if (isRecording) monitoring = false }
    DisposableEffect(Unit) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE)
            as android.media.AudioManager
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
                devices = listInputDevices(ctx)
            }
            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
                devices = listInputDevices(ctx)
            }
        }
        am.registerAudioDeviceCallback(cb, null)
        onDispose {
            am.unregisterAudioDeviceCallback(cb)
            // Prova livello: chiudendo pannello/app si ferma. La
            // registrazione vera invece continua nel servizio
            // foreground (monitoring=false mentre registra).
            if (recorder.monitoring) {
                recorder.stopMonitor()
                AppState.addLog("Prova livello: fermata alla " +
                    "chiusura del pannello")
            }
        }
    }
    fun config() = RecorderConfig(sr, channels, systemAgc, gainDb.toDouble(),
        deviceId, gainMode, maxQuality, peakProtection,
        peakThreshold.toDouble(), safetyTrack)
    // vibrazione su clip (disattivabile)
    LaunchedEffect(recorder.clipEvents) {
        if (vibrate && recorder.clipEvents > 0 && (isRecording || monitoring)) {
            runCatching {
                val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE)
                    as android.os.Vibrator
                vib.vibrate(android.os.VibrationEffect.createOneShot(
                    120, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ingresso audio", style = MaterialTheme.typography.titleMedium)
        SuiteFilterChip(selected = deviceId == null, onClick = { deviceId = null },
            label = { Text("Automatico (sistema)", maxLines = 2) },
            modifier = Modifier.fillMaxWidth())
        devices.forEach { d ->
            SuiteFilterChip(selected = deviceId == d.id, onClick = { deviceId = d.id },
                label = { Text("${d.typeLabel}: ${d.name} · ${d.maxChannels} canali" +
                    if (d.sampleRates.isNotEmpty())
                        " · ${d.sampleRates.joinToString("/") { "${it / 1000}k" }}" else "",
                    maxLines = 2) },
                modifier = Modifier.fillMaxWidth())
            if (d.isBluetooth && deviceId == d.id)
                Text("⚠ Bluetooth = qualità chiamata ridotta. Per massima qualità " +
                    "usa microfono USB o cablato.",
                    color = MaterialTheme.colorScheme.error)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Qualità massima", style = MaterialTheme.typography.bodyLarge)
                Text("Sorgente grezza UNPROCESSED se supportata, frequenza/canali " +
                    "migliori del dispositivo (96 kHz solo se dichiarati davvero), " +
                    "float32 o PCM16 secondo supporto. Android non consegna " +
                    "24 bit: non lo promettiamo.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = maxQuality, onCheckedChange = { maxQuality = it })
        }
        if (!maxQuality) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(16000, 44100, 48000).forEach { rate ->
                    SuiteFilterChip(selected = sr == rate, onClick = { sr = rate },
                        label = { Text("${rate / 1000}k", maxLines = 2) })
                }
                SuiteFilterChip(selected = channels == 1, onClick = { channels = 1 },
                    label = { Text("Mono", maxLines = 2) })
                SuiteFilterChip(selected = channels == 2, onClick = { channels = 2 },
                    label = { Text("Stereo", maxLines = 2) })
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteFilterChip(selected = channels == 1, onClick = { channels = 1 },
                    label = { Text("Mono", maxLines = 2) })
                SuiteFilterChip(selected = channels == 2, onClick = { channels = 2 },
                    label = { Text("Stereo se il mic lo supporta",
                        maxLines = 2) })
            }
        }
        Text("Guadagno ingresso", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(GainMode.CONSIGLIATA to "Consigliata",
                   GainMode.MANUALE to "Manuale",
                   GainMode.AUTOMATICO to "Automatico").forEach { (mode, label) ->
                SuiteFilterChip(selected = gainMode == mode,
                    onClick = { gainMode = mode },
                    label = { Text(label, maxLines = 2) })
            }
        }
        Text(when (gainMode) {
            GainMode.CONSIGLIATA -> "Auto dolce solo in prova livello, poi " +
                "guadagno bloccato in registrazione: dinamica intatta, qualità massima."
            GainMode.AUTOMATICO -> "Auto dolce continuo: target picco -9 dB, " +
                "movimenti lenti, niente pumping."
            GainMode.MANUALE -> "Slider manuale, regolabile anche mentre registri."
        }, style = MaterialTheme.typography.bodySmall)
        if (gainMode == GainMode.MANUALE || monitoring || isRecording) {
            Text("Guadagno: ${"%.1f".format(
                if (gainMode == GainMode.MANUALE) gainDb.toDouble()
                else recorder.currentGainDb)} dB" +
                if (gainMode != GainMode.MANUALE) " (auto)" else "")
            if (gainMode == GainMode.MANUALE) {
                Slider(gainDb, { gainDb = it; recorder.manualGainDb = it.toDouble() },
                    valueRange = -24f..24f)
            }
        }
        Text("Il guadagno è digitale, dopo il convertitore: se il microfono " +
            "satura già all'ingresso non si recupera. In quel caso abbassa il " +
            "guadagno hardware del microfono o allontanati.",
            style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Protezione picchi (consigliata)",
                    style = MaterialTheme.typography.bodyLarge)
                Text("Analisi DSP locale con look-ahead 8 ms: se un picco " +
                    "supera la soglia riduce il guadagno solo su quel tratto, " +
                    "poi ritorna graduale. Limiter sicurezza -1 dB incluso. " +
                    "Se il microfono satura prima dell'app serve headroom: " +
                    "abbassa il guadagno hardware o allontanati.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = peakProtection, onCheckedChange = { peakProtection = it })
        }
        if (peakProtection) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Soglia:")
                listOf(-1f, -3f, -6f).forEach { th ->
                    SuiteFilterChip(selected = peakThreshold == th,
                        onClick = { peakThreshold = th },
                        label = { Text("${th.toInt()} dB", maxLines = 2) })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Traccia di sicurezza -12 dB", style = MaterialTheme.typography.bodyLarge)
                Text("Copia dello stesso ingresso 12 dB più bassa, recuperabile " +
                    "se la principale clippa. Se il segnale arriva già clippato " +
                    "dal microfono, anche lei lo sarà: la protezione vera è " +
                    "il margine.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = safetyTrack, onCheckedChange = { safetyTrack = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Vibrazione se satura", Modifier.weight(1f))
            Switch(checked = vibrate, onCheckedChange = { vibrate = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("AGC di sistema", style = MaterialTheme.typography.bodyLarge)
                Text("Solo con sorgente MIC; con UNPROCESSED resta spento. " +
                    "Default OFF per massima qualità.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = systemAgc, onCheckedChange = { systemAgc = it })
        }
        if (isRecording || monitoring) {
            LevelMeter(recorder, recTick)
            if (recorder.clipLatch) {
                Text("⚠ SATURAZIONE! Abbassa il guadagno o allontanati. " +
                    "Eventi: ${recorder.clipEvents}, campioni saturi: " +
                    "${recorder.clippedSamples}",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleMedium)
                SuiteOutlinedButton(onClick = { recorder.resetClip() }) {
                    Text("Reset indicatore CLIP", maxLines = 2)
                }
            }
            if (recorder.gainReductionDb < -0.1)
                Text("Protezione picchi: riduzione " +
                    "${"%.1f".format(recorder.gainReductionDb)} dB",
                    color = MaterialTheme.colorScheme.primary)
            if (recorder.trendWarning)
                Text("⚠ I picchi stanno crescendo: guadagno base abbassato " +
                    "automaticamente, valuta di allontanarti.",
                    color = MaterialTheme.colorScheme.error)
            Text("Ingresso effettivo: ${recorder.routedDevice}\n" +
                "Formato effettivo: ${recorder.formatUsed}\n" +
                "Sorgente: ${recorder.sourceUsed}",
                style = MaterialTheme.typography.bodySmall)
        }
        if (isRecording) {
            Text(when {
                    isStopping -> "Salvataggio registrazione… " +
                        RecordingHub.fmtDur(elapsedSec.toDouble())
                    isPaused -> "❚❚ In pausa · " +
                        RecordingHub.fmtDur(elapsedSec.toDouble()) +
                        " registrati" +
                        if (pauseReason.isNotBlank())
                            " · $pauseReason" else ""
                    else -> "● Registrazione in corso · " +
                        RecordingHub.fmtDur(elapsedSec.toDouble())
                }, style = MaterialTheme.typography.titleMedium,
                color = if (isPaused)
                    MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error)
            Text("Puoi chiudere questa finestra o uscire dall'app: " +
                "la registrazione continua in background. Pausa/" +
                "Riprendi/Stop e salva sono anche nella notifica; " +
                "l'indicatore microfono di sistema resta visibile. " +
                "In pausa il microfono e' davvero fermo.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteOutlinedButton(
                    onClick = { if (isPaused) onResume() else onPause() },
                    enabled = !isStopping,
                    modifier = Modifier.weight(1f)) {
                    Icon(if (isPaused) Icons.Filled.PlayArrow
                         else Icons.Filled.Pause, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPaused) "Riprendi" else "Pausa",
                        maxLines = 2)
                }
                SuiteButton(onClick = { onStop() }, enabled = !isStopping,
                    modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Stop, null); Spacer(Modifier.width(6.dp))
                    Text("Stop e salva", maxLines = 2)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteOutlinedButton(onClick = {
                    if (monitoring) { recorder.stopMonitor(); monitoring = false }
                    else onStart(config(), true).also { monitoring = recorder.monitoring }
                }, modifier = Modifier.weight(1f)) {
                    Text(if (monitoring) "Ferma prova livello" else "Prova livello",
                        maxLines = 2)
                }
                SuiteButton(onClick = {
                    if (monitoring) { recorder.stopMonitor(); monitoring = false }
                    onStart(config(), false)
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Mic, null); Spacer(Modifier.width(6.dp))
                    Text("Registra", maxLines = 2)
                }
            }
            if (recorder.hasSafetyTrack) {
                SuiteOutlinedButton(onClick = {
                    recorder.safetyAudio("Registrazione (sicurezza -12 dB)")
                        ?.let(onSafety)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Usa traccia di sicurezza -12 dB",
                        maxLines = 2)
                }
            }
            Text("Consiglio: fai prima la Prova livello parlando/cantando al " +
                "volume vero, sistema il guadagno nella zona -12..-6 dB, poi registra. " +
                "Registrando puoi uscire dall'app: continua in " +
                "background con notifica Pausa/Riprendi/Stop.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Stepper chiaro -/+ con reset: testi mai tagliati, target grandi. */
@Composable
private fun StepperRow(label: String, valueText: String,
                       onMinus: () -> Unit, onPlus: () -> Unit,
                       onReset: () -> Unit, minusEnabled: Boolean = true,
                       plusEnabled: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuiteOutlinedButton(onClick = onMinus, enabled = minusEnabled,
                modifier = Modifier.weight(1f)) {
                Text("−", fontSize = 20.sp, maxLines = 1)
            }
            Text(valueText, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1.4f), maxLines = 2)
            SuiteOutlinedButton(onClick = onPlus, enabled = plusEnabled,
                modifier = Modifier.weight(1f)) {
                Text("+", fontSize = 20.sp, maxLines = 1)
            }
            SuiteOutlinedButton(onClick = onReset,
                modifier = Modifier.weight(1.2f)) {
                Text("Reset", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
                      format: (Float) -> String, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${format(value)}", style = MaterialTheme.typography.bodyMedium)
        Slider(value, onChange, valueRange = range)
    }
}

@Composable
private fun HistoryPanel(history: List<Pair<String, PcmAudio>>, histIndex: Int,
                         onJump: (Int) -> Unit, onAB: (Boolean) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Cronologia modifiche", style = MaterialTheme.typography.titleMedium)
        Text("Tocca uno stato per tornarci. Annulla e Ripristina in alto fanno " +
            "lo stesso un passo alla volta; con Prima/Dopo confronti a orecchio.",
            style = MaterialTheme.typography.bodyMedium)
        if (history.isEmpty()) Text("Nessuna modifica ancora.")
        history.forEachIndexed { i, (label, _) ->
            val current = i == histIndex
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (current) Icons.Filled.PlayCircle else Icons.Filled.History,
                    null, tint = if (current) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${i + 1}. $label" + if (current) "  ← sei qui" else "",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f))
                if (!current) SuiteOutlinedButton(onClick = { onJump(i) }) {
                    Text(if (i < histIndex) "Torna qui" else "Vai qui",
                        maxLines = 2)
                }
            }
        }
        if (histIndex > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteButton(onClick = { onAB(true) }, modifier = Modifier.weight(1f)) {
                    Text("▶ Prima", maxLines = 2)
                }
                SuiteButton(onClick = { onAB(false) }, modifier = Modifier.weight(1f)) {
                    Text("▶ Dopo", maxLines = 2)
                }
            }
        }
    }
}

/**
 * Intent esplicito di ritorno stem a VoceLibera (v1.4.4): ACTION_SEND
 * audio/wav sul pacchetto di ritorno, EXTRA_STREAM da FileProvider con
 * grant di lettura (flag + ClipData, cosi' il permesso vale anche con
 * intent esplicito), ORIGIN=AudioLibera, STEM_ID/LABEL/PROJECT_TOKEN e
 * metadati brano rimandati intatti.
 */
private fun stemReturnIntent(ctx: Context, file: File, stem: StemHandoff,
                             a: PcmAudio): Intent {
    val uri = FileProvider.getUriForFile(ctx,
        "${ctx.packageName}.fileprovider", file)
    return Intent(Intent.ACTION_SEND).apply {
        type = "audio/wav"
        setPackage(stem.returnPackage)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(ctx.contentResolver, file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra(SuiteContract.EXTRA_ORIGIN, SuiteContract.ORIGIN_AUDIOLIBERA)
        putExtra(SuiteContract.EXTRA_TITLE,
            stem.meta.title?.ifBlank { null } ?: a.name)
        putExtra(SuiteContract.EXTRA_STEM_ID, stem.stemId)
        putExtra(SuiteContract.EXTRA_STEM_LABEL, stem.stemLabel)
        stem.projectToken?.let {
            putExtra(SuiteContract.EXTRA_PROJECT_TOKEN, it) }
        putExtra(SuiteContract.EXTRA_RETURN_PACKAGE, stem.returnPackage)
        stem.meta.artist?.let { putExtra(SuiteContract.EXTRA_ARTIST, it) }
        stem.meta.album?.let { putExtra(SuiteContract.EXTRA_ALBUM, it) }
        stem.meta.year?.let { putExtra(SuiteContract.EXTRA_YEAR, it) }
        stem.meta.track?.let { putExtra(SuiteContract.EXTRA_TRACK, it) }
        stem.meta.genre?.let { putExtra(SuiteContract.EXTRA_GENRE, it) }
        stem.meta.coverUri?.let {
            putExtra(SuiteContract.EXTRA_COVER_URI, it) }
        putExtra(SuiteContract.EXTRA_DURATION_MS,
            (a.durationSec * 1000).toLong())
    }
}

/**
 * Card stem sincronizzato (v1.4.4): visibile sopra le schede finche'
 * l'audio aperto e' lo stem ricevuto da VoceLibera. Preset "Migliora
 * strumento" con anteprima Prima/Dopo (sulla selezione se presente,
 * come gli altri effetti; il preset si applica sempre a tutto lo stem
 * per non rompere la sincronizzazione) e rimando a VoceLibera.
 */
@Composable
private fun StemCard(a: PcmAudio, stem: StemHandoff,
                     originalFrames: Int, originalSr: Int,
                     onPreview: (String, (PcmAudio) -> PcmAudio) -> Unit,
                     onApplyPreset: () -> Unit,
                     onSendBack: () -> Unit) {
    val analysis = remember(a) { analyze(a) }
    val weak = isWeakStem(analysis.peakDb, analysis.rmsDb)
    val durationChanged = originalFrames > 0 && a.frames != originalFrames
    val srChanged = originalSr > 0 && a.sampleRate != originalSr
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.GraphicEq, null,
                tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Stem sincronizzato da VoceLibera: ${stem.stemLabel}",
                style = MaterialTheme.typography.titleMedium)
        }
        Text(buildString {
            append(stem.meta.title?.ifBlank { null } ?: a.name)
            stem.meta.summaryLine()?.let { append("\n$it") }
            append("\nProgetto VoceLibera: " +
                (stem.projectToken ?: "(nessun token: VoceLibera lo " +
                    "riconoscerà dallo stem)"))
            if (stem.meta.coverUri != null)
                append(" · copertina presente, rimandata indietro")
            append("\n${fmtTime(a.durationSec)} · ${a.sampleRate} Hz · " +
                if (a.channels == 1) "mono" else "stereo")
            append(" · picco ${"%.1f".format(analysis.peakDb)} dB · " +
                "RMS ${"%.1f".format(analysis.rmsDb)} dB")
        }, style = MaterialTheme.typography.bodyMedium)
        if (durationChanged || srChanged) {
            Text("⚠ Durata/sample rate diversi dallo stem ricevuto " +
                "(${fmtTime(originalFrames.toDouble() / max(1, originalSr))} " +
                "a $originalSr Hz): probabilmente tagli o conversioni. " +
                "Rimandandolo così in VoceLibera potrebbe non " +
                "allinearsi più con gli altri stem.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("Stessa durata e sample rate dello stem ricevuto: " +
                "resta sincronizzato con gli altri stem. Il preset " +
                "non cambia durata, sample rate né canali.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (weak) {
            Text("Stem debole: il preset lo alza al massimo di +3 dB " +
                "e salta il denoise, per non rendere evidenti gli " +
                "artefatti di separazione.",
                style = MaterialTheme.typography.bodyMedium)
        }
        Text("Preset \"Migliora strumento\" (DSP locale, non IA): " +
            "declip solo se c'è saturazione, denoise spettrale " +
            "controllato (max 3,5 dB, saltato se non sicuro), EQ " +
            "leggera per ${stem.stemLabel.lowercase()}, compressore " +
            "dolce, guadagno prudente, limiter −1 dB. Applicato a " +
            "tutto lo stem, annullabile con Annulla in alto.",
            style = MaterialTheme.typography.bodyMedium)
        Text("Avviso artefatti: uno stem separato può contenere " +
            "residui degli altri strumenti o effetto acquario. Il " +
            "preset li rende meno evidenti, non li elimina: " +
            "confronta Prima/Dopo prima di applicare.",
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onPreview("Prima (stem originale)") { audio -> audio }
            }, modifier = Modifier.weight(1f)) {
                Text("▶ Prima", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onPreview("Dopo (Migliora strumento)") { audio ->
                    val res = enhanceStem(audio, stem.stemId)
                    res.report.notes.forEach {
                        AppState.addLog("Anteprima preset stem: $it") }
                    res.audio
                }
            }, modifier = Modifier.weight(1f)) {
                Text("▶ Dopo (anteprima)", maxLines = 2)
            }
        }
        SuiteButton(onClick = onApplyPreset, modifier = Modifier.fillMaxWidth()) {
            Text("Applica \"Migliora strumento\" (annullabile)", maxLines = 2)
        }
        SuiteButton(onClick = onSendBack, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp))
            Text("Rimanda a VoceLibera", maxLines = 2)
        }
        Text("Il rimando esporta il WAV corrente (16 bit, stesso " +
            "sample rate) e lo invia solo a VoceLibera con stem, " +
            "progetto e metadati: rientra nel suo progetto " +
            "sincronizzato. Se VoceLibera non è installata te lo " +
            "dico chiaramente e non invio niente.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ConsigliPanel(a: PcmAudio, selStart: Int, selEnd: Int,
                          origin: String?,
                          onOp: (String, (PcmAudio) -> PcmAudio) -> Unit,
                          onGoTab: (Int) -> Unit,
                          onSeekSelect: (Int, Int) -> Unit) {
    val analysis = remember(a) { analyze(a) }
    val silences = remember(a) { detectSilences(a, -45.0, 0.4) }
    val noiseDb = remember(a) {
        val mono = a.monoMix()
        val win = max(1, a.sampleRate / 10)
        val levels = ArrayList<Double>()
        var i = 0
        while (i + win <= mono.size) {
            var sum = 0.0
            for (f in i until i + win) { val v = mono[f].toDouble(); sum += v * v }
            levels.add(linToDb(sqrt(sum / win)))
            i += win
        }
        levels.sort()
        if (levels.isEmpty()) -90.0
        else levels[(levels.size / 10).coerceAtMost(levels.size - 1)]
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lightbulb, null,
                tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Consigli per questo audio", style = MaterialTheme.typography.titleMedium)
        }
        Text("Analisi automatica sul telefono (DSP locale, non IA generativa): " +
            "misuro il file e ti dico cosa conviene fare e cosa evitare. " +
            "Ogni azione è annullabile con Annulla in alto.",
            style = MaterialTheme.typography.bodyMedium)
        Text("Misure: picco ${"%.1f".format(analysis.peakDb)} dB · " +
            "RMS ${"%.1f".format(analysis.rmsDb)} dB · " +
            "campioni saturi ${"%.3f".format(analysis.clipPercent)}% · " +
            "rumore stimato ${"%.0f".format(noiseDb)} dB · " +
            "silenzi lunghi ${silences.size} · DC ${"%.4f".format(analysis.dcOffset)}",
            style = MaterialTheme.typography.bodyMedium)
        if (analysis.clipPercent > 0.01) {
            Text("⚠ C'è saturazione (clipping): le cime dell'onda sono tagliate. " +
                "La riparazione ricostruisce le cime e il limiter di sicurezza " +
                "riporta il picco a −1 dB, così non distorce più.",
                color = MaterialTheme.colorScheme.error)
            SuiteButton(onClick = {
                onOp("Ripara clipping (consigliato)") { audio ->
                    safetyLimit(applyAll(audio) { seg ->
                        declipChannel(seg, 0.999f, 0.8f).first
                    }, -1.0).first
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Ripara clipping + limiter −1 dB", maxLines = 2)
            }
            Text("Da NON fare: alzare guadagno, EQ o makeup del compressore " +
                "finché c'è saturazione: peggiora la distorsione.")
        } else if (analysis.peakDb > -3) {
            Text("Picco alto (${"%.1f".format(analysis.peakDb)} dB) ma senza saturazione: " +
                "non alzare più il volume; se serve più presenza usa il compressore " +
                "consigliato in Effetti, makeup 0.")
        }
        if (analysis.peakDb < -12) {
            Text("Registrazione bassa (picco ${"%.1f".format(analysis.peakDb)} dB): " +
                "normalizzare a −1 dB la porta al volume giusto senza saturare.")
            SuiteButton(onClick = {
                onOp("Normalizza −1 dB (consigliato)") { normalizePeak(it, -1.0) }
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Normalizza a −1 dB", maxLines = 2)
            }
        }
        if (kotlin.math.abs(analysis.dcOffset) > 0.005) {
            Text("C'è un offset DC (${"%.3f".format(analysis.dcOffset)}): sposta l'onda " +
                "e ruba headroom. Rimuovilo prima di altri effetti.")
            SuiteButton(onClick = {
                onOp("Rimuovi DC (consigliato)") { removeDc(it) }
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Rimuovi offset DC", maxLines = 2)
            }
        }
        if (noiseDb > -50) {
            Text("Rumore di fondo stimato ${"%.0f".format(noiseDb)} dB: se senti fruscio, " +
                "seleziona un tratto di solo rumore (pausa) e usa la riduzione rumore " +
                "in Silenzi con i valori Consigliati (8 dB). Non esagerare: oltre " +
                "12 dB la voce diventa metallica, soprattutto sulla musica.")
            SuiteOutlinedButton(onClick = { onGoTab(3) }, modifier = Modifier.fillMaxWidth()) {
                Text("Vai a Silenzi: riduzione rumore", maxLines = 2)
            }
        }
        if (silences.isNotEmpty()) {
            val first = silences.first()
            Text("${silences.size} silenzi lunghi rilevati (primo a " +
                "${fmtTime(first.startFrame.toDouble() / a.sampleRate)}). " +
                "Puoi accorciarli senza tagliare le parole.")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteOutlinedButton(onClick = {
                    onSeekSelect(first.startFrame, first.endFrame)
                }, modifier = Modifier.weight(1f)) {
                    Text("Mostra il primo", maxLines = 2)
                }
                SuiteButton(onClick = {
                    onOp("Accorcia silenzi (consigliato)") { audio ->
                        val zones = detectSilences(audio, -45.0, 0.4)
                        val margin = (0.150 * audio.sampleRate).roundToInt()
                        var result = audio
                        for (z in zones.asReversed()) {
                            val keepStart = z.startFrame + margin
                            val keepEnd = z.endFrame - margin
                            if (keepEnd > keepStart &&
                                z.startFrame > 0 && z.endFrame < audio.frames)
                                result = deleteRange(result, keepStart, keepEnd)
                        }
                        result
                    }
                }, modifier = Modifier.weight(1f)) {
                    Text("Accorcia silenzi", maxLines = 2)
                }
            }
        }
        Text("Per la voce: il passa-alto 80 Hz toglie rimbombi senza toccare la voce.")
        SuiteOutlinedButton(onClick = {
            onOp("Passa-alto 80 Hz (consigliato)") { audio ->
                applyAll(audio) { seg -> highPass(audio.sampleRate, 80.0).process(seg) }
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Applica passa-alto 80 Hz", maxLines = 2)
        }
        val fromVoce = origin?.contains("VoceLibera", true) == true ||
            a.name.contains("voce", true)
        if (fromVoce || analysis.crestDb > 12) {
            Text("Voce " + (if (fromVoce) "separata da VoceLibera" else "secca") +
                ": un riverbero leggero la rimette nell'ambiente. Consigliato " +
                "Voce calda (mix 16%) o Karaoke (28%) se canti su una base. " +
                "Evita mix oltre 45%: le parole si impastano; feedback eco " +
                "oltre 65% accumula e distorce.")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SuiteButton(onClick = {
                    onOp("Riverbero Voce calda (consigliato)") { audio ->
                        applyReverb(audio, selStart, selEnd, 0.35, 1.2, 0.16,
                            0.65, 10.0, true)
                    }
                }, modifier = Modifier.weight(1f)) {
                    Text("Voce calda", maxLines = 2)
                }
                SuiteButton(onClick = {
                    onOp("Riverbero Karaoke (consigliato)") { audio ->
                        applyReverb(audio, selStart, selEnd, 0.50, 1.6, 0.28,
                            0.50, 20.0, true)
                    }
                }, modifier = Modifier.weight(1f)) {
                    Text("Karaoke", maxLines = 2)
                }
                SuiteOutlinedButton(onClick = {
                    onOp("Eco voce (consigliato)") { audio ->
                        applyDelay(audio, selStart, selEnd, 280.0, 0.32, 0.22,
                            4500.0, true)
                    }
                }, modifier = Modifier.weight(1f)) {
                    Text("Eco 280 ms", maxLines = 2)
                }
            }
        }
        Text("Ordine consigliato: 1) DC e clipping 2) rumore 3) silenzi " +
            "4) EQ/compressore dolci 5) normalizza o limiter alla fine. " +
            "Confronta sempre Prima/Dopo e annulla se non convince.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EditPanel(a: PcmAudio, selStart: Int, selEnd: Int, hasClipboard: Boolean,
                      onOp: (String, (PcmAudio) -> PcmAudio) -> Unit,
                      onCopy: () -> Unit, onCut: () -> Unit, onPaste: () -> Unit) {
    var silenceSec by rememberSaveable { mutableFloatStateOf(1f) }
    var gainDb by rememberSaveable { mutableFloatStateOf(0f) }
    var fadeCurve by rememberSaveable { mutableIntStateOf(1) }
    val hasSel = selEnd > selStart
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Modifica fine", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = onCut, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.ContentCut, null); Text("Taglia", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = onCopy, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.ContentCopy, null); Text("Copia", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = onPaste, enabled = hasClipboard,
                modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.ContentPaste, null); Text("Incolla", maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onOp("Elimina selezione") { deleteRange(it, selStart, selEnd) }
            }, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Delete, null); Text("Elimina", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onOp("Ritaglia a selezione") { sliceAudio(it, selStart, selEnd) }
            }, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Text("Ritaglia", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onOp("Silenzia selezione") {
                    applyRange(it, selStart, selEnd) { seg -> FloatArray(seg.size) }
                }
            }, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Text("Silenzia", maxLines = 2)
            }
        }
        SliderRow("Inserisci silenzio al cursore/inizio selezione", silenceSec, 0.1f..10f,
            { "%.1f s".format(it) }) { silenceSec = it }
        SuiteOutlinedButton(onClick = {
            onOp("Inserisci silenzio") { audio ->
                val frames = (silenceSec * audio.sampleRate).roundToInt()
                insertAudio(audio, selStart,
                    PcmAudio("silenzio", audio.sampleRate, audio.channels,
                        FloatArray(frames * audio.channels)))
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Inserisci silenzio", maxLines = 2)
        }
        Text("Curve fade", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Lineare", "Coseno", "Esponenziale").forEachIndexed { i, label ->
                SuiteFilterChip(selected = fadeCurve == i, onClick = { fadeCurve = i },
                    label = { Text(label, maxLines = 2) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onOp("Fade in selezione") { fadeRange(it, selStart, selEnd, true, fadeCurve) }
            }, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Text("Fade in", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onOp("Fade out selezione") { fadeRange(it, selStart, selEnd, false, fadeCurve) }
            }, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Text("Fade out", maxLines = 2)
            }
        }
        SliderRow("Guadagno", gainDb, -24f..24f, { "%.1f dB".format(it) }) { gainDb = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                val g = dbToLin(gainDb.toDouble()).toFloat()
                onOp("Guadagno selezione") {
                    applyRange(it, selStart, selEnd) { seg ->
                        FloatArray(seg.size) { i -> seg[i] * g } }
                }
            }, enabled = hasSel, modifier = Modifier.weight(1f)) {
                Text("A selezione", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                val g = dbToLin(gainDb.toDouble()).toFloat()
                onOp("Guadagno tutto") {
                    applyAll(it) { seg -> FloatArray(seg.size) { i -> seg[i] * g } }
                }
            }, modifier = Modifier.weight(1f)) {
                Text("A tutto", maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onOp("Normalizza picco -1 dB") { normalizePeak(it, -1.0) }
            }, modifier = Modifier.weight(1f)) {
                Text("Normalizza picco", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onOp("Normalizza RMS -16 dB") { normalizeRms(it, -16.0) }
            }, modifier = Modifier.weight(1f)) {
                Text("Normalizza RMS", maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = { onOp("Rimuovi DC offset") { removeDc(it) } },
                modifier = Modifier.weight(1f)) {
                Text("Rimuovi DC", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onOp("Inverti polarità") {
                    applyAll(it) { seg -> FloatArray(seg.size) { i -> -seg[i] } }
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Inverti", maxLines = 2)
            }
        }
    }
}

@Composable
private fun EffectsPanel(a: PcmAudio, selStart: Int, selEnd: Int,
                         onOp: (String, (PcmAudio) -> PcmAudio) -> Unit,
                         onPreview: (String, (PcmAudio) -> PcmAudio) -> Unit) {
    // EQ in memoria cambiando sezione (v1.6.0).
    var eq by EffectsSession.eqState
    var eqTick by EffectsSession.eqTickState
    var compThr by rememberSaveable { mutableFloatStateOf(-18f) }
    var compRatio by rememberSaveable { mutableFloatStateOf(2.5f) }
    var compMakeup by rememberSaveable { mutableFloatStateOf(0f) }
    var limiterCeil by rememberSaveable { mutableFloatStateOf(-1f) }
    var hpFreq by rememberSaveable { mutableFloatStateOf(80f) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var semitones by rememberSaveable { mutableIntStateOf(0) }
    var tempoPct by rememberSaveable { mutableIntStateOf(100) }
    var revPreset by rememberSaveable { mutableStateOf("Voce calda") }
    var revSize by rememberSaveable { mutableFloatStateOf(0.35f) }
    var revTail by rememberSaveable { mutableFloatStateOf(1.2f) }
    var revMix by rememberSaveable { mutableFloatStateOf(0.16f) }
    var revDamp by rememberSaveable { mutableFloatStateOf(0.65f) }
    var revPre by rememberSaveable { mutableFloatStateOf(10f) }
    var echoMs by rememberSaveable { mutableFloatStateOf(280f) }
    var echoFb by rememberSaveable { mutableFloatStateOf(0.32f) }
    var echoMix by rememberSaveable { mutableFloatStateOf(0.22f) }
    var echoDamp by rememberSaveable { mutableFloatStateOf(4500f) }
    var extendTail by rememberSaveable { mutableStateOf(true) }
    var tapTimes by remember { mutableStateOf<List<Long>>(emptyList()) }
    val hasSel = selEnd > selStart
    fun ranged(transform: (FloatArray, Int) -> FloatArray): (PcmAudio) -> PcmAudio = { audio ->
        if (hasSel) applyRange(audio, selStart, selEnd) { transform(it, audio.sampleRate) }
        else applyAll(audio) { transform(it, audio.sampleRate) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Effetti", style = MaterialTheme.typography.titleMedium)
        Text(if (hasSel) "Applicati alla selezione" else "Applicati a tutto il file",
            style = MaterialTheme.typography.bodySmall)
        Text("Equalizzatore 5 bande", style = MaterialTheme.typography.titleMedium)
        SuiteOutlinedButton(onClick = {
            eq = floatArrayOf(-2f, 0f, 1.5f, 2f, 0f); eqTick++
        }) { Text("Consigliato voce: bassi −2, medi +1.5, presenza +2",
            maxLines = 2) }
        EQ_FREQS.forEachIndexed { i, freq ->
            SliderRow("${freq.roundToInt()} Hz", eq[i], -15f..15f,
                { "%.0f dB".format(it) }) { v ->
                    eq = eq.copyOf().also { it[i] = v }; eqTick++
                }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onPreview("EQ") { ranged { seg, sr ->
                    eqChannel(seg, sr, DoubleArray(5) { eq[it].toDouble() }) }(it) }
            }, modifier = Modifier.weight(1f)) { Text("Anteprima EQ", maxLines = 2) }
            SuiteButton(onClick = {
                onOp("Equalizzatore") { ranged { seg, sr ->
                    eqChannel(seg, sr, DoubleArray(5) { eq[it].toDouble() }) }(it) }
            }, modifier = Modifier.weight(1f)) { Text("Applica EQ", maxLines = 2) }
        }
        Text("Compressore", style = MaterialTheme.typography.titleMedium)
        SuiteOutlinedButton(onClick = {
            compThr = -18f; compRatio = 2.5f; compMakeup = 0f
        }) { Text("Consigliato voce: soglia −18 dB, rapporto 2.5, makeup 0",
            maxLines = 2) }
        SliderRow("Soglia", compThr, -48f..0f, { "%.0f dB".format(it) }) { compThr = it }
        SliderRow("Rapporto", compRatio, 1f..20f, { "%.1f:1".format(it) }) { compRatio = it }
        SliderRow("Makeup", compMakeup, 0f..24f, { "%.0f dB".format(it) }) { compMakeup = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onPreview("Compressore") { ranged { seg, sr ->
                    compressorChannel(seg, sr, compThr.toDouble(), compRatio.toDouble(),
                        10.0, 200.0, compMakeup.toDouble()) }(it) }
            }, modifier = Modifier.weight(1f)) { Text("Anteprima", maxLines = 2) }
            SuiteButton(onClick = {
                onOp("Compressore") { ranged { seg, sr ->
                    compressorChannel(seg, sr, compThr.toDouble(), compRatio.toDouble(),
                        10.0, 200.0, compMakeup.toDouble()) }(it) }
            }, modifier = Modifier.weight(1f)) { Text("Applica", maxLines = 2) }
        }
        Text("Limiter e passa-alto anti-rimbombo", style = MaterialTheme.typography.titleMedium)
        SliderRow("Tetto limiter", limiterCeil, -12f..0f, { "%.1f dB".format(it) }) { limiterCeil = it }
        SliderRow("Passa-alto", hpFreq, 20f..400f, { "%.0f Hz".format(it) }) { hpFreq = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteButton(onClick = {
                onOp("Limiter") { ranged { seg, sr ->
                    limiterChannel(seg, sr, limiterCeil.toDouble()) }(it) }
            }, modifier = Modifier.weight(1f)) { Text("Applica limiter", maxLines = 2) }
            SuiteButton(onClick = {
                onOp("Passa-alto") { ranged { seg, sr ->
                    highPass(sr, hpFreq.toDouble()).process(seg) }(it) }
            }, modifier = Modifier.weight(1f)) { Text("Applica HP", maxLines = 2) }
        }
        Text("Velocità (resample: cambia anche il pitch, dichiarato)",
            style = MaterialTheme.typography.titleMedium)
        SliderRow("Velocità", speed, 0.5f..2f, { "%.2fx".format(it) }) { speed = it }
        SuiteButton(onClick = {
            onOp("Velocità ${"%.2f".format(speed)}x") { audio ->
                val chans = (0 until audio.channels).map { c ->
                    resampleChannel(audio.channelData(c), audio.sampleRate,
                        (audio.sampleRate / speed).roundToInt())
                }
                val frames = chans[0].size
                val out = FloatArray(frames * audio.channels)
                for (f in 0 until frames) for (c in 0 until audio.channels)
                    out[f * audio.channels + c] = chans[c][f]
                audio.copy(data = out)
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Applica velocità a tutto", maxLines = 2)
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Tonalità e tempo", style = MaterialTheme.typography.titleMedium)
        Text("Cambia tonalità senza cambiare durata, o tempo senza cambiare " +
            "tonalità (motore locale WSOLA, offline). " +
            if (hasSel) "Applicato alla selezione, con crossfade ai giunti."
            else "Applicato a tutto il file.",
            style = MaterialTheme.typography.bodySmall)
        StepperRow("Tonalità (semitoni, −12…+12)",
            (if (semitones > 0) "+" else "") + "$semitones st",
            onMinus = { if (semitones > -12) semitones-- },
            onPlus = { if (semitones < 12) semitones++ },
            onReset = { semitones = 0 },
            minusEnabled = semitones > -12, plusEnabled = semitones < 12)
        StepperRow("Tempo (50%…150%, 100% = originale)",
            "$tempoPct%" + if (tempoPct != 100)
                " (${if (tempoPct > 100) "+" else ""}${tempoPct - 100}%)" else "",
            onMinus = { if (tempoPct > 50) tempoPct -= 5 },
            onPlus = { if (tempoPct < 150) tempoPct += 5 },
            onReset = { tempoPct = 100 },
            minusEnabled = tempoPct > 50, plusEnabled = tempoPct < 150)
        if (tempoPct != 100) Text(
            "Con tempo diverso da 100% la durata cambia: " +
                if (hasSel) "la selezione si allunga/accorcia e il resto " +
                    "del file si sposta."
                else "il file si allunga/accorcia in proporzione.",
            style = MaterialTheme.typography.bodySmall)
        if (kotlin.math.abs(semitones) >= 7) Text(
            "⚠ Oltre ±7 semitoni gli artefatti si sentono (grana, formante " +
                "spostato sulla voce): confronta Prima/Dopo prima di applicare.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onPreview("Prima (originale)") { audio -> audio }
            }, modifier = Modifier.weight(1f)) {
                Text("▶ Prima", maxLines = 2)
            }
            SuiteOutlinedButton(onClick = {
                onPreview("Tonalità/Tempo") { audio ->
                    pitchTempoSegment(audio, selStart, selEnd,
                        semitones, tempoPct)
                }
            }, modifier = Modifier.weight(1f)) {
                Text("▶ Dopo (anteprima)", maxLines = 2)
            }
        }
        SuiteButton(onClick = {
            val label = "Tonalità ${if (semitones > 0) "+" else ""}$semitones st" +
                " · Tempo $tempoPct%"
            onOp(label) { audio ->
                applyPitchTempo(audio, selStart, selEnd, semitones, tempoPct)
            }
        }, enabled = semitones != 0 || tempoPct != 100,
            modifier = Modifier.fillMaxWidth()) {
            Text("Applica tonalità/tempo (annullabile)", maxLines = 2)
        }
        Text("Dopo aver applicato puoi confrontare con Prima/Dopo in alto, " +
            "annullare dalla cronologia ed esportare come sempre.",
            style = MaterialTheme.typography.bodySmall)
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Riverbero", style = MaterialTheme.typography.titleMedium)
        Text("Ambiente algoritmico originale, stereo. " +
            if (hasSel) "Applicato alla selezione: la coda si ferma alla fine " +
                "della selezione."
            else if (extendTail) "Il file si allunga con la coda del riverbero."
            else "Coda troncata alla fine del file (con fade).",
            style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Stanza" to floatArrayOf(0.30f, 0.9f, 0.15f, 0.50f, 5f),
                "Sala" to floatArrayOf(0.55f, 1.8f, 0.22f, 0.45f, 15f),
                "Chiesa" to floatArrayOf(0.90f, 4.5f, 0.32f, 0.35f, 40f),
                "Karaoke" to floatArrayOf(0.50f, 1.6f, 0.28f, 0.50f, 20f),
                "Voce calda" to floatArrayOf(0.35f, 1.2f, 0.16f, 0.65f, 10f),
            ).forEach { (name, p) ->
                SuiteFilterChip(selected = revPreset == name, onClick = {
                    revPreset = name
                    revSize = p[0]; revTail = p[1]; revMix = p[2]
                    revDamp = p[3]; revPre = p[4]
                }, label = { Text(name, maxLines = 2) })
            }
        }
        SliderRow("Dimensione ambiente", revSize, 0f..1f,
            { "%.0f%%".format(it * 100) }) { revSize = it; revPreset = "" }
        SliderRow("Durata coda", revTail, 0.2f..8f,
            { "%.1f s".format(it) }) { revTail = it; revPreset = "" }
        SliderRow("Quantità (mix)", revMix, 0f..0.8f,
            { "%.0f%%".format(it * 100) }) { revMix = it; revPreset = "" }
        SliderRow("Smorzamento alti", revDamp, 0f..1f,
            { "%.0f%%".format(it * 100) }) { revDamp = it; revPreset = "" }
        SliderRow("Pre-ritardo", revPre, 0f..120f,
            { "%.0f ms".format(it) }) { revPre = it; revPreset = "" }
        if (revMix > 0.45f) Text("⚠ Mix sopra il 45%: le parole si impastano, " +
            "soprattutto sulla voce. Per cantare di solito 15–30% basta.",
            color = MaterialTheme.colorScheme.error)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Estendi il file con la coda", Modifier.weight(1f))
            Switch(checked = extendTail, onCheckedChange = { extendTail = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onPreview("Riverbero") { audio ->
                    applyReverb(audio, selStart, selEnd, revSize.toDouble(),
                        revTail.toDouble(), revMix.toDouble(), revDamp.toDouble(),
                        revPre.toDouble(), extendTail)
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Anteprima", maxLines = 2)
            }
            SuiteButton(onClick = {
                onOp("Riverbero" + if (revPreset.isNotEmpty()) " $revPreset" else "") { audio ->
                    applyReverb(audio, selStart, selEnd, revSize.toDouble(),
                        revTail.toDouble(), revMix.toDouble(), revDamp.toDouble(),
                        revPre.toDouble(), extendTail)
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Applica riverbero", maxLines = 2)
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Eco / Delay", style = MaterialTheme.typography.titleMedium)
        Text("Ripetizioni a tempo, stereo, con filtro sugli echi. " +
            if (hasSel) "Applicato alla selezione."
            else if (extendTail) "Il file si allunga con le ultime ripetizioni."
            else "Ripetizioni troncate alla fine del file.",
            style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                echoMs = 280f; echoFb = 0.32f; echoMix = 0.22f; echoDamp = 4500f
            }) { Text("Consigliato voce karaoke", maxLines = 2) }
            listOf(90, 100, 120).forEach { bpm ->
                SuiteFilterChip(selected = echoMs == 60000f / bpm,
                    onClick = { echoMs = 60000f / bpm },
                    label = { Text("$bpm BPM", maxLines = 2) })
            }
            SuiteOutlinedButton(onClick = {
                val now = System.currentTimeMillis()
                val last = tapTimes.lastOrNull()
                if (last != null && now - last in 200..2000) {
                    tapTimes = (tapTimes + now).takeLast(5)
                    val diffs = tapTimes.zipWithNext { x, y -> y - x }
                    echoMs = diffs.average().toFloat().coerceIn(30f, 1500f)
                } else tapTimes = listOf(now)
            }) { Text("Tap tempo", maxLines = 2) }
        }
        SliderRow("Tempo eco", echoMs, 30f..1500f,
            { "%.0f ms".format(it) }) { echoMs = it }
        SliderRow("Ripetizioni (feedback)", echoFb, 0f..0.85f,
            { "%.0f%%".format(it * 100) }) { echoFb = it }
        SliderRow("Quantità (mix)", echoMix, 0f..0.8f,
            { "%.0f%%".format(it * 100) }) { echoMix = it }
        SliderRow("Filtro echi (taglio alti)", echoDamp, 500f..12000f,
            { "%.0f Hz".format(it) }) { echoDamp = it }
        if (echoFb > 0.65f) Text("⚠ Feedback sopra il 65%: gli echi durano a " +
            "lungo e possono accumularsi fino a distorcere. Il limiter di " +
            "sicurezza protegge, ma l'effetto si impasta.",
            color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                onPreview("Eco") { audio ->
                    applyDelay(audio, selStart, selEnd, echoMs.toDouble(),
                        echoFb.toDouble(), echoMix.toDouble(),
                        echoDamp.toDouble(), extendTail)
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Anteprima", maxLines = 2)
            }
            SuiteButton(onClick = {
                onOp("Eco ${echoMs.roundToInt()} ms") { audio ->
                    applyDelay(audio, selStart, selEnd, echoMs.toDouble(),
                        echoFb.toDouble(), echoMix.toDouble(),
                        echoDamp.toDouble(), extendTail)
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Applica eco", maxLines = 2)
            }
        }
    }
    }
}

@Composable
private fun SilenceNoisePanel(a: PcmAudio, selStart: Int, selEnd: Int,
                              noiseProf: FloatArray?,
                              onProfile: (FloatArray) -> Unit,
                              onOp: (String, (PcmAudio) -> PcmAudio) -> Unit,
                              onSeekSelect: (Int, Int) -> Unit,
                              onPreview: (String, (PcmAudio) -> PcmAudio) -> Unit) {
    var thrDb by rememberSaveable { mutableFloatStateOf(-45f) }
    var minDur by rememberSaveable { mutableFloatStateOf(0.5f) }
    var marginMs by rememberSaveable { mutableFloatStateOf(150f) }
    // Silenzi rilevati in memoria cambiando sezione (v1.6.0),
    // azzerati se cambia l'audio.
    remember(a) { SilenceSession.bind(a) }
    var silences by SilenceSession.silencesState
    var strengthDb by rememberSaveable { mutableFloatStateOf(8f) }
    var sensitivity by rememberSaveable { mutableFloatStateOf(0.4f) }
    var floorDb by rememberSaveable { mutableFloatStateOf(-20f) }
    var gateThr by rememberSaveable { mutableFloatStateOf(-45f) }
    var declipIntensity by rememberSaveable { mutableFloatStateOf(0.8f) }
    var softCeil by rememberSaveable { mutableFloatStateOf(-1f) }
    val clipZones = remember(a) { detectClipZones(a) }
    val analysis = remember(a) { analyze(a) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Silenzi", style = MaterialTheme.typography.titleMedium)
        SliderRow("Soglia silenzio", thrDb, -80f..-20f, { "%.0f dB".format(it) }) { thrDb = it }
        SliderRow("Durata minima", minDur, 0.1f..3f, { "%.1f s".format(it) }) { minDur = it }
        SliderRow("Margine da conservare", marginMs, 0f..1000f,
            { "%.0f ms".format(it) }) { marginMs = it }
        SuiteButton(onClick = {
            silences = detectSilences(a, thrDb.toDouble(), minDur.toDouble())
            AppState.addLog("Silenzi trovati: ${silences.size}")
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Rileva silenzi", maxLines = 2)
        }
        silences.take(30).forEach { z ->
            SuiteOutlinedButton(onClick = { onSeekSelect(z.startFrame, z.endFrame) },
                modifier = Modifier.fillMaxWidth()) {
                Text("Silenzio ${fmtTime(z.startFrame.toDouble() / a.sampleRate)} → " +
                    "${fmtTime(z.endFrame.toDouble() / a.sampleRate)}",
                    maxLines = 2)
            }
        }
        if (silences.size > 30) Text("…e altri ${silences.size - 30}",
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteButton(onClick = {
                onOp("Trim silenzi inizio/fine") { audio ->
                    val zones = detectSilences(audio, thrDb.toDouble(), 0.05)
                    val margin = (marginMs / 1000 * audio.sampleRate).roundToInt()
                    var start = 0; var end = audio.frames
                    zones.firstOrNull()?.let {
                        if (it.startFrame == 0) start = max(0, it.endFrame - margin)
                    }
                    zones.lastOrNull()?.let {
                        if (it.endFrame == audio.frames)
                            end = min(audio.frames, it.startFrame + margin)
                    }
                    if (end > start) sliceAudio(audio, start, end) else audio
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Trim inizio/fine", maxLines = 2)
            }
            SuiteButton(onClick = {
                onOp("Accorcia silenzi interni") { audio ->
                    val zones = detectSilences(audio, thrDb.toDouble(), minDur.toDouble())
                    val margin = (marginMs / 1000 * audio.sampleRate).roundToInt()
                    var result = audio
                    // Dal fondo, così gli indici restano validi
                    for (z in zones.asReversed()) {
                        val keepStart = z.startFrame + margin
                        val keepEnd = z.endFrame - margin
                        if (keepEnd > keepStart &&
                            z.startFrame > 0 && z.endFrame < audio.frames)
                            result = deleteRange(result, keepStart, keepEnd)
                    }
                    result
                }
            }, modifier = Modifier.weight(1f)) {
                Text("Accorcia interni", maxLines = 2)
            }
        }
        SliderRow("Gate dolce: soglia", gateThr, -80f..-20f,
            { "%.0f dB".format(it) }) { gateThr = it }
        SuiteOutlinedButton(onClick = {
            onOp("Gate dolce") {
                applyAll(it) { seg -> gateChannel(seg, it.sampleRate,
                    gateThr.toDouble(), 24.0) }
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Applica gate dolce a tutto", maxLines = 2)
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Riduzione rumore spettrale", style = MaterialTheme.typography.titleMedium)
        SuiteOutlinedButton(onClick = {
            strengthDb = 8f; sensitivity = 0.4f; floorDb = -20f
        }) { Text("Consigliato: 8 dB, sensibilità 0.4, pavimento −20 dB",
            maxLines = 2) }
        Text("Come Audacity: seleziona un tratto di solo rumore/silenzio, " +
            "acquisisci il profilo, poi applica. Il denoise IA DeepFilterNet3 " +
            "arriva nella prossima versione: qui niente etichette finte.",
            style = MaterialTheme.typography.bodySmall)
        SuiteButton(onClick = {
            val seg = if (selEnd > selStart) sliceAudio(a, selStart, selEnd) else a
            onProfile(noiseProfile(seg.monoMix()))
        }, enabled = selEnd > selStart, modifier = Modifier.fillMaxWidth()) {
            Text(if (noiseProf == null) "1 · Profilo dalla selezione"
                 else "1 · Profilo acquisito ✓ (riacquisisci)",
                maxLines = 2)
        }
        SliderRow("Riduzione", strengthDb, 0f..30f, { "%.0f dB".format(it) }) { strengthDb = it }
        SliderRow("Sensibilità", sensitivity, 0f..1f, { "%.2f".format(it) }) { sensitivity = it }
        SliderRow("Pavimento rumore", floorDb, -48f..-6f, { "%.0f dB".format(it) }) { floorDb = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SuiteOutlinedButton(onClick = {
                val prof = noiseProf ?: return@SuiteOutlinedButton
                onPreview("Riduzione rumore") { audio ->
                    applyAll(audio) { seg -> spectralDenoiseChannel(seg, prof,
                        strengthDb.toDouble(), sensitivity.toDouble(), floorDb.toDouble()) }
                }
            }, enabled = noiseProf != null, modifier = Modifier.weight(1f)) {
                Text("Anteprima", maxLines = 2)
            }
            SuiteButton(onClick = {
                val prof = noiseProf ?: return@SuiteButton
                onOp("Riduzione rumore") { audio ->
                    if (selEnd > selStart)
                        applyRange(audio, selStart, selEnd) { seg ->
                            spectralDenoiseChannel(seg, prof, strengthDb.toDouble(),
                                sensitivity.toDouble(), floorDb.toDouble()) }
                    else applyAll(audio) { seg ->
                        spectralDenoiseChannel(seg, prof, strengthDb.toDouble(),
                            sensitivity.toDouble(), floorDb.toDouble()) }
                }
            }, enabled = noiseProf != null, modifier = Modifier.weight(1f)) {
                Text("2 · Applica", maxLines = 2)
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Clipping e saturazione microfono", style = MaterialTheme.typography.titleMedium)
        Text("Campioni saturi: ${analysis.clipSamples} " +
            "(${"%.3f".format(analysis.clipPercent)}%) · zone: ${clipZones.size}",
            style = MaterialTheme.typography.bodyMedium)
        clipZones.take(20).forEach { z ->
            SuiteOutlinedButton(onClick = { onSeekSelect(z.startFrame, z.endFrame) },
                modifier = Modifier.fillMaxWidth()) {
                Text("Saturazione ${fmtTime(z.startFrame.toDouble() / a.sampleRate)} → " +
                    fmtTime(z.endFrame.toDouble() / a.sampleRate),
                    maxLines = 2)
            }
        }
        SliderRow("Intensità riparazione declipping", declipIntensity, 0f..1f,
            { "%.0f%%".format(it * 100) }) { declipIntensity = it }
        SuiteButton(onClick = {
            onOp("Ripara clipping") { audio ->
                applyAll(audio) { seg ->
                    declipChannel(seg, 0.999f, declipIntensity).first }
            }
        }, enabled = clipZones.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text("Ripara clipping (interpolazione)", maxLines = 2)
        }
        Text("Dopo la riparazione i picchi ricostruiti possono superare 0 dB: " +
            "normalizza o applica il limiter prima di esportare.",
            style = MaterialTheme.typography.bodySmall)
        SliderRow("Soft limiter anti-saturazione: tetto", softCeil, -12f..0f,
            { "%.1f dB".format(it) }) { softCeil = it }
        SuiteOutlinedButton(onClick = {
            onOp("Soft limiter") {
                applyAll(it) { seg -> softLimitChannel(seg, softCeil.toDouble()) }
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Applica soft limiter", maxLines = 2)
        }
    }
}

@Composable
private fun AnalysisPanel(a: PcmAudio, selStart: Int, selEnd: Int) {
    val target = if (selEnd > selStart) sliceAudio(a, selStart, selEnd) else a
    val an: Analysis = remember(target) { analyze(target) }
    val spectrum = remember(target) { spectrumDb(target.monoMix()) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(if (selEnd > selStart) "Analisi selezione" else "Analisi file",
            style = MaterialTheme.typography.titleLarge)
        Text("Picco: ${"%.2f".format(an.peakDb)} dBFS\n" +
            "RMS: ${"%.2f".format(an.rmsDb)} dBFS\n" +
            "LUFS integrato approssimato: ${"%.1f".format(an.lufsApprox)} LUFS " +
            "(stima, non certificata EBU R128)\n" +
            "Crest factor: ${"%.1f".format(an.crestDb)} dB\n" +
            "DC offset: ${"%.5f".format(an.dcOffset)}\n" +
            "Campioni saturi: ${an.clipSamples} (${"%.3f".format(an.clipPercent)}%)\n" +
            "Durata: ${fmtTime(target.durationSec)} · ${target.sampleRate} Hz · " +
            if (target.channels == 1) "mono" else "stereo",
            style = MaterialTheme.typography.bodyMedium)
        Text("Spettro FFT (pannello opaco)", style = MaterialTheme.typography.titleMedium)
        var specStart by remember { mutableStateOf(0f) }
        var specSpan by remember { mutableStateOf(1f) }
        Canvas(Modifier.fillMaxWidth().height(180.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color(0xFF0A0E18))
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newSpan = (specSpan / zoom).coerceIn(0.05f, 1f)
                    val anchor = specStart + centroid.x / size.width * specSpan
                    specStart = (anchor - centroid.x / size.width * newSpan -
                        pan.x / size.width * newSpan).coerceIn(0f, 1f - newSpan)
                    specSpan = newSpan
                }
            }) {
            val w = size.width; val h = size.height
            // Griglia -20/-40/-60 dB
            for (db in listOf(-20f, -40f, -60f)) {
                val y = h * (-db / 90f)
                drawLine(Color(0xFF33415E), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            val bins = spectrum.size
            var prev: Offset? = null
            for (x in 0 until w.toInt() step 2) {
                // Scala logaritmica in frequenza
                val frac = specStart + x / w * specSpan
                val bin = (Math.pow(10.0, frac * kotlin.math.log10(bins.toDouble())))
                    .toInt().coerceIn(1, bins - 1)
                val db = spectrum[bin].coerceIn(-90f, 0f)
                val y = h * (-db / 90f)
                val p = Offset(x.toFloat(), y)
                prev?.let { drawLine(Color(0xFF6EE7A8), it, p, strokeWidth = 2f) }
                prev = p
            }
        }
        Text("Asse frequenza logaritmico, 0 dB in alto, -90 dB in basso. Pinch sullo spettro per zoomare le frequenze.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ExportPanel(a: PcmAudio, lastExport: File?,
                        stem: StemHandoff? = null,
                        onExported: (File, String) -> Unit,
                        onBusy: (String?, Float) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by rememberSaveable { mutableStateOf("WAV") }
    var bits by rememberSaveable { mutableIntStateOf(16) }
    var bitrate by rememberSaveable { mutableIntStateOf(192) }
    var sampleRate by rememberSaveable { mutableIntStateOf(a.sampleRate) }
    var channels by rememberSaveable { mutableIntStateOf(a.channels) }
    var dither by rememberSaveable { mutableStateOf(true) }
    var fileName by rememberSaveable(a.name) { mutableStateOf(a.name) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Export", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("WAV", "FLAC", "MP3").forEach { f ->
                SuiteFilterChip(selected = format == f, onClick = { format = f },
                    label = { Text(f, maxLines = 2) },
                    modifier = Modifier.weight(1f))
            }
        }
        if (format == "WAV") {
            Text("Bit depth WAV", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(16, 24, 32).forEach { b ->
                    SuiteFilterChip(selected = bits == b, onClick = { bits = b },
                        label = { Text(if (b == 32) "32 float" else "$b bit",
                            maxLines = 2) })
                }
            }
        }
        if (format == "FLAC") {
            Text("Bit depth FLAC (lossless, encoder originale verbatim: " +
                "file più grandi, qualità identica)", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(16, 24).forEach { b ->
                    SuiteFilterChip(selected = bits == b, onClick = { bits = b },
                        label = { Text("$b bit", maxLines = 2) })
                }
            }
        }
        if (format == "MP3") {
            Text("Bitrate MP3 CBR (LAME via jump3r): $bitrate kbps",
                style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(64, 96, 128, 160, 192, 256, 320).forEach { br ->
                    SuiteFilterChip(selected = bitrate == br, onClick = { bitrate = br },
                        label = { Text("$br", maxLines = 2) })
                }
            }
        }
        Text("Sample rate", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(16000, 22050, 32000, 44100, 48000, 96000)
                .filter { it <= 48000 || a.sampleRate >= 96000 }
                .forEach { rate ->
                    SuiteFilterChip(selected = sampleRate == rate,
                        onClick = { sampleRate = rate },
                        label = { Text("${rate / 1000.0}k", maxLines = 2) })
                }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            SuiteFilterChip(selected = channels == 1, onClick = { channels = 1 },
                label = { Text("Mono", maxLines = 2) })
            SuiteFilterChip(selected = channels == 2, onClick = { channels = 2 },
                label = { Text("Stereo", maxLines = 2) })
            Spacer(Modifier.weight(1f))
            Text("Dither", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = dither, onCheckedChange = { dither = it })
        }
        Text("Dither TPDF applicato solo riducendo a 16/24 bit da float.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(fileName, { fileName = it },
            label = { Text("Nome file") }, modifier = Modifier.fillMaxWidth(),
            singleLine = true)
        SuiteButton(onClick = {
            scope.launch {
                onBusy("Export $format", 0f)
                try {
                    val ext = format.lowercase()
                    val safeName = fileName.ifBlank { "AudioLibera" }
                        .replace(Regex("[^A-Za-z0-9 _-]"), "_")
                    val outFile = File(ctx.cacheDir, "$safeName.$ext")
                    withContext(Dispatchers.IO) {
                        val converted = convertAudio(a, sampleRate, channels)
                        outFile.outputStream().buffered().use { os ->
                            when (format) {
                                "WAV" -> writeWav(converted,
                                    if (bits == 32) 32 else bits, dither, os)
                                "FLAC" -> writeFlac(converted,
                                    if (bits == 24) 24 else 16, dither, os) {
                                    onBusy("Export FLAC", it) }
                                else -> writeMp3(converted, bitrate, os) {
                                    onBusy("Export MP3", it) }
                            }
                        }
                        // Copia in Download/AudioLibera
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val values = ContentValues().apply {
                                put(MediaStore.Downloads.DISPLAY_NAME, outFile.name)
                                put(MediaStore.Downloads.MIME_TYPE, when (format) {
                                    "WAV" -> "audio/wav"; "FLAC" -> "audio/flac"
                                    else -> "audio/mpeg" })
                                put(MediaStore.Downloads.RELATIVE_PATH,
                                    "Download/AudioLibera")
                            }
                            val uri = ctx.contentResolver.insert(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            if (uri != null) ctx.contentResolver
                                .openOutputStream(uri)?.use { os ->
                                    outFile.inputStream().use { it.copyTo(os) } }
                        }
                    }
                    onExported(outFile,
                        "Esportato Download/AudioLibera/${outFile.name} " +
                        "(${"%.1f".format(outFile.length() / 1024.0)} KB)")
                } catch (e: Exception) {
                    onExported(File(ctx.cacheDir, "vuoto"), "Export fallito: ${e.message}")
                } finally { onBusy(null, 0f) }
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Esporta in Download/AudioLibera", maxLines = 2)
        }
        Text("Invia alle altre app della suite", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("com.davide.vocelibera" to "VoceLibera",
                   "com.davide.trascrivilibera" to "TrascriviLibera",
                   "com.davide.videolibera" to "VideoLibera")
                .forEach { (pkg, label) ->
                    SuiteButton(onClick = {
                        scope.launch {
                            try {
                                val installed = runCatching {
                                    ctx.packageManager.getPackageInfo(pkg, 0)
                                }.isSuccess
                                if (!installed) {
                                    onExported(File(ctx.cacheDir, "vuoto"),
                                        "$label non è installata: usa Condividi normale")
                                    return@launch
                                }
                                val isStemReturn = stem != null &&
                                    pkg == stem.returnPackage
                                val safeName = a.name.ifBlank { "AudioLibera" }
                                    .replace(Regex("[^A-Za-z0-9 _-]"), "_")
                                val tmp = if (isStemReturn)
                                    File(File(ctx.cacheDir, "stem-return")
                                        .apply { mkdirs() },
                                        stemReturnFileName(stem!!))
                                else File(ctx.cacheDir, "$safeName.wav")
                                withContext(Dispatchers.IO) {
                                    tmp.outputStream().buffered().use { os ->
                                        writeWav(a, 16, true, os)
                                    }
                                }
                                val uri = FileProvider.getUriForFile(ctx,
                                    "${ctx.packageName}.fileprovider", tmp)
                                val intent = if (isStemReturn)
                                    stemReturnIntent(ctx, tmp, stem!!, a)
                                else Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/wav"
                                    setPackage(pkg)
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(SuiteContract.EXTRA_ORIGIN,
                                        SuiteContract.ORIGIN_AUDIOLIBERA)
                                    putExtra(SuiteContract.EXTRA_TITLE,
                                        a.name)
                                    if (pkg == "com.davide.videolibera") {
                                        // Ponte karaoke: apre VideoLibera
                                        // sulla scheda Karaoke con questa base.
                                        putExtra("com.davide.suite.MODE", "karaoke")
                                        putExtra("com.davide.suite.DURATION_MS",
                                            (a.durationSec * 1000).toLong())
                                    }
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                ctx.startActivity(intent)
                                AppState.addLog("Inviato a $label ($pkg)")
                            } catch (e: Exception) {
                                onExported(File(ctx.cacheDir, "vuoto"),
                                    "Invio a $label fallito: ${e.message}")
                            }
                        }
                    }, modifier = Modifier.weight(1f)) {
                        Text(if (stem != null && pkg == stem.returnPackage)
                                "Rimanda stem a $label" else "Invia a $label",
                            maxLines = 2)
                    }
                }
        }
        if (lastExport != null && lastExport.exists() && lastExport.length() > 0) {
            SuiteOutlinedButton(onClick = {
                runCatching {
                    val uri = FileProvider.getUriForFile(ctx,
                        "${ctx.packageName}.fileprovider", lastExport)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "audio/*"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(intent, "Condividi audio"))
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp))
                Text("Condividi ultimo export", maxLines = 2)
            }
        }
    }
}

@Composable
private fun ProjectsPanel(a: PcmAudio, projectTick: Int,
                          onSaved: () -> Unit,
                          onOpen: (PcmAudio) -> Unit,
                          onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(a.name) { mutableStateOf(a.name) }
    val projects = remember(projectTick) { listProjects(ctx) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Progetti sul telefono", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(name, { name = it }, label = { Text("Nome progetto") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        SuiteButton(onClick = {
            scope.launch(Dispatchers.IO) {
                val id = "p" + System.currentTimeMillis()
                saveProject(ctx, a.copy(name = name.ifBlank { a.name }), id)
                withContext(Dispatchers.Main) { onSaved() }
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Save, null); Spacer(Modifier.width(6.dp))
            Text("Salva progetto", maxLines = 2)
        }
        if (projects.isEmpty()) Text("Nessun progetto salvato. L'autosave " +
            "dell'ultima modifica è sempre disponibile all'avvio.",
            style = MaterialTheme.typography.bodySmall)
        projects.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2)
                    Text("${fmtTime(p.frames.toDouble() / p.sampleRate)} · " +
                        "${p.sampleRate} Hz · ${if (p.channels == 1) "mono" else "stereo"}",
                        style = MaterialTheme.typography.bodySmall)
                }
                SuiteButton(onClick = {
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) { loadProject(p.dir) }
                        if (loaded != null) onOpen(loaded)
                    }
                }) { Text("Apri", maxLines = 2) }
                SuiteIconButton(onClick = {
                    p.dir.deleteRecursively(); onChanged()
                }) { Icon(Icons.Filled.Delete, "Elimina progetto") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LibraryMusic, null)
            Spacer(Modifier.width(8.dp))
            Text("I progetti sono PCM float sul telefono: riapertura senza " +
                "perdita, nessuna sincronizzazione cloud.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ---------- Strumenti (Fase 4): accompagnamento DSP, NON IA ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrumentiPanel(a: PcmAudio, selStart: Int, selEnd: Int,
                           onOp: (String, (PcmAudio) -> PcmAudio) -> Unit,
                           onPreview: (String, (PcmAudio) -> PcmAudio) -> Unit,
                           onToast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    // Analisi accordi in memoria cambiando sezione (v1.6.0),
    // azzerata se cambia l'audio.
    remember(a) { StrumentiSession.bind(a) }
    var analysis by StrumentiSession.analysisState
    var segments by StrumentiSession.segmentsState
    var analyzing by StrumentiSession.analyzingState
    var error by StrumentiSession.errorState
    var style by rememberSaveable { mutableIntStateOf(0) }
    var bpm by rememberSaveable { mutableFloatStateOf(100f) }
    var bassGain by rememberSaveable { mutableFloatStateOf(55f) }
    var pianoGain by rememberSaveable { mutableFloatStateOf(45f) }
    var stringsGain by rememberSaveable { mutableFloatStateOf(40f) }
    var originalGain by rememberSaveable { mutableFloatStateOf(100f) }
    var bassOn by rememberSaveable { mutableStateOf(true) }
    var pianoOn by rememberSaveable { mutableStateOf(true) }
    var stringsOn by rememberSaveable { mutableStateOf(true) }
    var transpose by rememberSaveable { mutableIntStateOf(0) }
    var editIndex by StrumentiSession.editIndexState
    val hasSel = selEnd > selStart

    fun settings() = AccompSettings(
        style = style, bpm = bpm.toDouble(),
        bassGain = bassGain / 100f, pianoGain = pianoGain / 100f,
        stringsGain = stringsGain / 100f, originalGain = originalGain / 100f,
        bassOn = bassOn, pianoOn = pianoOn, stringsOn = stringsOn,
        transposeSemitones = transpose)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Aggiungi strumenti alla base", style = MaterialTheme.typography.titleMedium)
            Text("Accompagnamento sintetizzato sul telefono (basso, piano, archi) " +
                "seguendo gli accordi rilevati nella base. È DSP classico " +
                "dichiarato, NON intelligenza artificiale: nessun modello " +
                "scaricato, tutto offline. I modelli IA aperti per generare " +
                "accompagnamenti oggi sono o non commerciali (MusicGen/JASCO) " +
                "o multi-gigabyte da GPU (ACE-Step/YuE): non onesti da " +
                "promettere sul telefono in questa fase.",
                style = MaterialTheme.typography.bodyMedium)
            Text("Limiti: solo accordi maggiori/minori, metrica 4/4 assunta, " +
                "timbri sintetizzati semplici. Accordi e tonalità sono " +
                "correggibili qui sotto; decide sempre l'orecchio.",
                style = MaterialTheme.typography.bodySmall)
            SuiteButton(onClick = {
                analyzing = true; error = null
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.Default) { analyzeHarmony(a) }
                        analysis = result; segments = result.segments; editIndex = -1
                        if (result.bpm in 40.0..200.0) bpm = result.bpm.toFloat()
                        AppState.addLog("Strumenti DSP: tonalità ${result.keyName} " +
                            "(conf ${result.keyConfidence}%), " +
                            "${result.segments.size} accordi, BPM " +
                            "%.0f".format(result.bpm))
                        onToast("Analisi accordi: tonalità ${result.keyName}, " +
                            "${result.segments.size} accordi")
                    } catch (e: Exception) {
                        error = "Analisi fallita: ${e.message}"
                        AppState.addLog("Strumenti DSP: analisi fallita ${e.message}")
                    } finally { analyzing = false }
                }
            }, enabled = !analyzing, modifier = Modifier.fillMaxWidth()) {
                Text(if (analyzing) "Analizzo accordi e tonalità…"
                     else if (analysis == null) "Analizza accordi e tonalità"
                     else "Analizza di nuovo", maxLines = 2)
            }
            if (analyzing) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let {
                Text("⚠ $it", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
            }
            val an = analysis
            if (an != null) {
                Text("Tonalità rilevata: ${an.keyName} " +
                    "(confidenza ${an.keyConfidence}%) · BPM stimato: " +
                    if (an.bpm > 0) "%.0f".format(an.bpm) else "non stimato",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold)
                if (an.keyConfidence < 50 || an.meanConfidence < 45) Text(
                    "⚠ Confidenza bassa: la base potrebbe essere già ricca, " +
                    "con voce sopra, o in una tonalità relativa (es. Do " +
                    "maggiore / La minore si somigliano). Controlla gli " +
                    "accordi qui sotto e correggi quelli sbagliati prima " +
                    "di applicare.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
                Text("Accordi rilevati (${segments.size}) — tocca un accordo " +
                    "per correggerlo:",
                    style = MaterialTheme.typography.titleMedium)
                segments.forEachIndexed { i, seg ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${fmtTime(seg.startSec)} → ${fmtTime(seg.endSec)}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1.2f))
                        SuiteFilterChip(selected = editIndex == i,
                            onClick = { editIndex = if (editIndex == i) -1 else i },
                            label = { Text("${seg.name} · ${seg.confidence}%",
                                maxLines = 2) })
                    }
                }
                if (editIndex in segments.indices) {
                    val seg = segments[editIndex]
                    Text("Correggi accordo ${editIndex + 1} " +
                        "(${fmtTime(seg.startSec)} → ${fmtTime(seg.endSec)}):",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NOTE_NAMES_IT.forEachIndexed { pc, name ->
                            SuiteFilterChip(selected = seg.rootPc == pc, onClick = {
                                segments = segments.mapIndexed { j, s2 ->
                                    if (j == editIndex) s2.copy(rootPc = pc) else s2 }
                            }, label = { Text(name, maxLines = 1) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SuiteFilterChip(selected = !seg.minor, onClick = {
                            segments = segments.mapIndexed { j, s2 ->
                                if (j == editIndex) s2.copy(minor = false) else s2 }
                        }, label = { Text("Maggiore", maxLines = 1) })
                        SuiteFilterChip(selected = seg.minor, onClick = {
                            segments = segments.mapIndexed { j, s2 ->
                                if (j == editIndex) s2.copy(minor = true) else s2 }
                        }, label = { Text("Minore", maxLines = 1) })
                        SuiteOutlinedButton(onClick = { editIndex = -1 }) {
                            Text("Fatto", maxLines = 1)
                        }
                    }
                }
                Text("Tonalità manuale: se sai la tonalità vera, scegli la " +
                    "fondamentale e gli strumenti vengono trasposti di " +
                    "conseguenza (la base non cambia).",
                    style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NOTE_NAMES_IT.forEachIndexed { pc, name ->
                        var diff = pc - an.keyRootPc
                        if (diff > 6) diff -= 12; if (diff < -6) diff += 12
                        SuiteFilterChip(selected = transpose == diff, onClick = {
                            transpose = diff
                            onToast("Strumenti trasposti di $diff semitoni " +
                                "(tonalità manuale $name)")
                        }, label = { Text(name, maxLines = 1) })
                    }
                }
                StepperRow("Trasposizione strumenti (semitoni)",
                    (if (transpose > 0) "+" else "") + "$transpose st",
                    onMinus = { if (transpose > -12) transpose-- },
                    onPlus = { if (transpose < 12) transpose++ },
                    onReset = { transpose = 0 },
                    minusEnabled = transpose > -12, plusEnabled = transpose < 12)
            }
        }
        if (analysis != null && segments.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Stile e volumi", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Ballata", "Pop", "Morbido").forEachIndexed { i, label ->
                        SuiteFilterChip(selected = style == i, onClick = { style = i },
                            label = { Text(label, maxLines = 1) })
                    }
                }
                Text(when (style) {
                    1 -> "Pop: basso a ottavi e arpeggio piano a ottavi."
                    2 -> "Morbido: basso lungo, archi e accordo piano dolce."
                    else -> "Ballata: basso sul 1 e sul 3, arpeggio piano a quarti, archi."
                }, style = MaterialTheme.typography.bodySmall)
                SliderRow("Tempo pattern (BPM, correggibile)", bpm, 40f..200f,
                    { "%.0f BPM".format(it) }) { bpm = it }
                Text("Se il BPM stimato è metà o doppio del vero (ambiguità " +
                    "d'ottava), correggilo qui: i pattern seguono questo valore.",
                    style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Basso", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                    Switch(bassOn, { bassOn = it })
                }
                if (bassOn) SliderRow("Volume basso", bassGain, 0f..150f,
                    { "%.0f%%".format(it) }) { bassGain = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Piano (arpeggio sintetizzato)", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                    Switch(pianoOn, { pianoOn = it })
                }
                if (pianoOn) SliderRow("Volume piano", pianoGain, 0f..150f,
                    { "%.0f%%".format(it) }) { pianoGain = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Archi / pad", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                    Switch(stringsOn, { stringsOn = it })
                }
                if (stringsOn) SliderRow("Volume archi", stringsGain, 0f..150f,
                    { "%.0f%%".format(it) }) { stringsGain = it }
                SliderRow("Volume base originale nel mix", originalGain, 0f..120f,
                    { "%.0f%%".format(it) }) { originalGain = it }
                Text("Se il mix supera il tetto, tutto viene abbassato in " +
                    "proporzione (niente clipping); il limiter di sicurezza " +
                    "resta attivo come sempre.",
                    style = MaterialTheme.typography.bodySmall)
                Text(if (hasSel) "Anteprima sulla selezione; Applica su tutto il file."
                     else "Anteprima e Applica su tutto il file.",
                    style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuiteOutlinedButton(onClick = {
                        onPreview("originale") { it }
                    }, modifier = Modifier.weight(1f)) {
                        Text("▶ A: originale", maxLines = 2)
                    }
                    SuiteButton(onClick = {
                        val segs = segments; val st = settings()
                        onPreview("con strumenti") { audio ->
                            renderAccompaniment(audio, segs, st) }
                    }, modifier = Modifier.weight(1f)) {
                        Text("▶ B: con strumenti", maxLines = 2)
                    }
                }
                SuiteButton(onClick = {
                    val segs = segments; val st = settings()
                    onOp("Aggiungi strumenti (DSP)") { audio ->
                        renderAccompaniment(audio, segs, st) }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Applica mix con strumenti", maxLines = 2)
                }
                SuiteOutlinedButton(onClick = {
                    val segs = segments; val st = settings()
                    onOp("Solo strumenti (DSP)") { audio ->
                        renderAccompaniment(audio, segs, st, soloInstruments = true) }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Applica solo strumenti (traccia separata da esportare)",
                        maxLines = 2)
                }
                Text("Dopo Applica puoi esportare da Export (WAV/FLAC/MP3) o " +
                    "inviare la base arricchita a KaraokeLibera/VoceLibera " +
                    "dalla condivisione. Annulla ripristina la base originale.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
