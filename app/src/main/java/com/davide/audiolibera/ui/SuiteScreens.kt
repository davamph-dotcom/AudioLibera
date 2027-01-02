package com.davide.audiolibera.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davide.audiolibera.AppState
import com.davide.audiolibera.ui.theme.AppPalette
import com.davide.audiolibera.ui.theme.BackgroundStyle
import com.davide.audiolibera.ui.theme.ThemeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Schermate comuni della suite (v1.2), aperte dall'ingranaggio flottante:
 * Aspetto (stessi sfondi/temi/palette di TrascriviLibera), Le tue app,
 * Info/limiti/licenze e log tecnico copiabile.
 */

@Composable
private fun SuiteCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().suiteExpand(), shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(
    background: BackgroundStyle, onBackground: (BackgroundStyle) -> Unit,
    themeMode: ThemeMode, onThemeMode: (ThemeMode) -> Unit,
    palette: AppPalette, onPalette: (AppPalette) -> Unit,
    animated: Boolean, onAnimated: (Boolean) -> Unit,
    glassIntensity: Float, onGlassIntensity: (Float) -> Unit,
    motionEnabled: Boolean = true,
    onMotionEnabled: (Boolean) -> Unit = {},
    motionStyle: MotionStyle = MotionStyle.DEFAULT,
    onMotionStyle: (MotionStyle) -> Unit = {},
    onBack: () -> Unit, onMessage: (String) -> Unit,
) {
    val ctxForMotion = LocalContext.current
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            PaddingValues(start = 16.dp, end = 16.dp,
                top = insets.calculateTopPadding() + 12.dp,
                bottom = insets.calculateBottomPadding() + 32.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SuiteIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro",
                    tint = MaterialTheme.colorScheme.onSurface)
            }
            Column {
                Text("Aspetto", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Text("Sfondo, tema, colori e le tue app",
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
            }
        }
        SuiteCard {
            Text("Sfondo", style = MaterialTheme.typography.titleLarge)
            BackgroundStyle.entries.forEach { style ->
                val selected = background == style
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(20.dp),
                        )
                        .suiteClickable { onBackground(style) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackgroundPreview(style)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(style.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                        Text(
                            style.desc, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (selected) Text("✓", style = MaterialTheme.typography.titleLarge)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Animazione sfondo", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Si mette in pausa da sola durante elaborazioni ed export",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = animated, onCheckedChange = onAnimated)
            }
            if (background != BackgroundStyle.MINIMALE) {
                Text("Intensità vetro: ${(glassIntensity * 100).toInt()}%", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = glassIntensity,
                    onValueChange = onGlassIntensity,
                    valueRange = 0f..1f,
                    thumb = {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
                        )
                    },
                )
            }
        }
        SuiteCard {
            Text("Animazioni interfaccia", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Movimento a molla SuiteMotion",
                        style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Pressione, cambio sezione e card. Waveform, " +
                            "playhead e transport non vengono animati " +
                            "durante riproduzione e registrazione.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = motionEnabled, onCheckedChange = {
                    onMotionEnabled(it)
                    SuiteMotionPrefs.setEnabled(ctxForMotion, it)
                })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MotionStyle.entries.forEach { style ->
                    SuiteFilterChip(
                        selected = motionStyle == style,
                        onClick = {
                            onMotionStyle(style)
                            SuiteMotionPrefs.setStyle(ctxForMotion, style)
                        },
                        label = { Text(style.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(motionStyle.desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SuiteCard {
            Text("Tema", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeMode.entries.forEach { mode ->
                    SuiteFilterChip(
                        selected = themeMode == mode,
                        onClick = { onThemeMode(mode) },
                        label = { Text(mode.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text("Colori", style = MaterialTheme.typography.titleLarge)
            Text(
                "\"Sistema\" segue i colori Material You del telefono; cerchi e forme " +
                    "geometriche seguono la palette scelta.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppPalette.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { entry ->
                        SuiteFilterChip(
                            selected = palette == entry,
                            onClick = { onPalette(entry) },
                            label = { Text(entry.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(entry.seed)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        SuiteAppsCard(onMessage)
        SuiteUpdateCard(onMessage)
        ShareAppCard(onMessage)
        InfoCard()
        LogCard(onMessage)
        Spacer(Modifier.height(8.dp))
    }
}

private data class SuiteApp(val name: String, val desc: String, val pkg: String)

private val suiteApps = listOf(
    SuiteApp("GuidedDebloat", "Debloat guidato senza root", "com.example.guideddebloat"),
    SuiteApp("All the Way Transfer", "Trasferimento dati Android → Android", "com.davide.allthewaytransfer"),
    SuiteApp("VoceLibera", "Voce e base separate sul telefono", "com.davide.vocelibera"),
    SuiteApp("TrascriviLibera", "Trascrizione offline con interlocutori", "com.davide.trascrivilibera"),
    SuiteApp("VideoLibera", "Convertitore e video karaoke", "com.davide.videolibera"),
    SuiteApp("KaraokeLibera", "Serata karaoke live e TV", "com.davide.karaokelibera"),
)

@Composable
private fun SuiteAppsCard(onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    // Le tre app della suite sono dichiarate in <queries> nel manifest:
    // rilevamento affidabile senza QUERY_ALL_PACKAGES.
    val installed = remember {
        suiteApps.associate { it.pkg to (ctx.packageManager.getLaunchIntentForPackage(it.pkg) != null) }
    }
    SuiteCard {
        Text("Le tue app", style = MaterialTheme.typography.titleLarge)
        Text(
            "La suite: stesso aspetto e stesso ingranaggio in ogni app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        suiteApps.forEach { app ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                    Text(
                        app.desc, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (installed[app.pkg] == true) {
                    SuiteButton(onClick = {
                        val intent = ctx.packageManager.getLaunchIntentForPackage(app.pkg)
                        if (intent != null) {
                            AppState.addLog("Suite: apro ${app.name}")
                            ctx.startActivity(intent)
                        } else onMessage("${app.name} non avviabile")
                    }) { Text("Apri", maxLines = 1, softWrap = false) }
                } else {
                    Text(
                        "Non installata", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard() {
    SuiteCard {
        Text("Info, limiti e licenze", style = MaterialTheme.typography.titleLarge)
        Text(
            "• AudioLibera v1.6.1: interfaccia ibrida approvata " +
                "da Davide (la card \"Cosa vuoi fare?\" di v1.6.0 " +
                "occupava troppo e la waveform non si vedeva): in " +
                "Editor barra sottile sezione/stato con pulsante " +
                "Sezioni collassabile e waveform massima subito " +
                "sotto, transport sempre visibile; nelle altre " +
                "sezioni stato in una riga e chip piccoli scorrevoli. " +
                "Annulla/Ripristina sotto l'onda, funzioni invariate. " +
                "v1.6.0: sezioni Editor, Strumenti, Allinea base e " +
                "voce, Progetti ed Export, una alla volta, stato " +
                "conservato cambiando sezione. " +
                "v1.5.3: pannello rapido con pressione lunga " +
                "sull'ingranaggio. v1.5.2: corretta la schermata " +
                "iniziale " +
                "SuiteMotion che poteva restare spostata a destra. " +
                "v1.5.1: nuova icona suite approvata. " +
                "v1.5.0: animazioni interfaccia SuiteMotion " +
                "(Fluido predefinito, Morbido/Vivace in Aspetto; waveform, " +
                "playhead e transport mai animati in riproduzione). " +
                "Editor audio originale in stile Audacity, tutto " +
                "offline sul telefono, senza account né pubblicità. Codice originale " +
                "ispirato a progetti open source, nessun codice di Audacity.\n" +
                "• Importa WAV/MP3/FLAC/M4A/AAC/OGG, registra dal microfono con " +
                "indicatore di saturazione, modifica fine con zoom e selezione al " +
                "millisecondo, undo/redo, progetti salvati sul telefono.\n" +
                "• Rumore: riduzione spettrale con profilo dal silenzio (stile " +
                "Audacity). Il denoise IA DeepFilterNet3 (MIT/Apache-2.0) è la fase " +
                "successiva: in questa v1.0 NON è incluso, niente etichette finte.\n" +
                "• Clipping: rilevamento zone sature e riparazione per " +
                "interpolazione; il declipping ricostruisce una stima, non il " +
                "segnale originale perso in registrazione.\n" +
                "• Export WAV 16/24 bit e 32 float, FLAC 16/24 (encoder " +
                "originale, frame verbatim: file più grandi ma lossless vero), " +
                "MP3 64–320 kbps CBR con jump3r (port Java di LAME, LGPL-2.1). " +
                "Sample rate e mono/stereo selezionabili, dither dichiarato.\n" +
                "• Limiti onesti: file molto lunghi occupano memoria (progetto " +
                "in RAM float, consigliati fino a ~20 minuti stereo); LUFS è " +
                "approssimato (non certificato EBU R128); velocità cambia anche " +
                "il pitch (resample), pitch separato non incluso in v1.0.\n" +
                "• Riproduzione in background (v1.2.5): notifica da lettore " +
                "musicale con Play/Pausa/Stop, -10s/+10s e seek; controlli da " +
                "schermata di blocco e cuffie/Bluetooth; pausa su chiamata o " +
                "altra app, volume ridotto sulle notifiche. In pausa oltre " +
                "30 minuti il servizio si chiude da solo. Anteprime effetti e " +
                "allineamento usano la stessa notifica.\n" +
                "• Registrazione in background (v1.4.1): uscendo dall'app " +
                "la registrazione continua davvero (servizio foreground " +
                "microfono, indicatore di sistema visibile), con notifica " +
                "tempo/livelli e Pausa/Riprendi/Stop e salva. In pausa il " +
                "microfono e' fermo; su chiamata/altra app che prende il " +
                "microfono va in pausa senza registrare silenzio e " +
                "riprende da sola. Stop salva sempre il progetto; i " +
                "campioni vanno su disco durante la presa, cosi' una " +
                "chiusura forzata non perde la registrazione.\n" +
                "• Strumenti (v1.4.0): accompagnamento basso/piano/archi " +
                "sintetizzato sul telefono seguendo gli accordi rilevati " +
                "(cromagramma + template, DSP classico dichiarato, NON IA: " +
                "i modelli IA aperti adatti sono non commerciali o " +
                "multi-gigabyte da GPU). Solo accordi maggiori/minori, " +
                "4/4 assunto, accordi/tonalità/BPM correggibili, " +
                "confidenza mostrata.\n" +
                "• Condividi app (v1.4.2): da Aspetto invia l'APK installato " +
                "(base + eventuali split insieme, SHA-256 copiabile) a un " +
                "telefono senza AudioLibera via Quick Share/Bluetooth/" +
                "Wi-Fi Direct dal menu di sistema, salvalo in Download " +
                "(ZIP con LEGGIMI e SHA256SUMS se ci sono split) oppure " +
                "mostra un QR locale temporaneo (stessa Wi-Fi/hotspot, " +
                "token, 10 minuti, Ferma/Aggiorna). Il permesso INTERNET " +
                "serve solo al server locale del QR: nessun server " +
                "esterno, editor e registrazione restano offline.\n" +
                "• Stem VoceLibera (v1.4.4): uno stem sincronizzato " +
                "inviato da VoceLibera Strumenti (batteria, basso, " +
                "chitarra, pianoforte, voce, cori, base...) apre una " +
                "card dedicata con preset \"Migliora strumento\" " +
                "(DSP locale: declip se serve, denoise controllato, " +
                "EQ leggera, compressore dolce, guadagno prudente, " +
                "limiter -1 dB; anteprima Prima/Dopo, annullabile) e " +
                "pulsante Rimanda a VoceLibera: WAV allo stesso sample " +
                "rate e durata, con stem/progetto/metadati, cosi' " +
                "rientra sincronizzato. Se tagli hanno cambiato la " +
                "durata viene dichiarato. Gli artefatti di separazione " +
                "si attenuano, non spariscono.\n" +
                "• Licenze: AudioLibera GPL-3.0; jump3r/LAME LGPL-2.1 " +
                "(lame.sourceforge.io); Jetpack Compose/Material3 Apache-2.0; " +
                "sorgente completa nello zip consegnato con l'APK. Sfondi Tech e " +
                "Stile PS2 nerd disegni originali, nessun asset Sony.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LogCard(onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val entries by AppState.log.collectAsState()
    val logText = entries.joinToString("\n")
    SuiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Log tecnico", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            SuiteOutlinedButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("AudioLibera log", logText))
                onMessage("Log copiato")
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Copia log", maxLines = 1, softWrap = false)
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            Text(
                logText.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace, fontSize = 11.sp,
            )
        }
        if (logText.isNotEmpty()) {
            SuiteOutlinedButton(onClick = { AppState.clearLog() }) {
                Text("Svuota log", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun BackgroundPreview(style: BackgroundStyle,
                              modifier: Modifier = Modifier.size(width = 72.dp, height = 52.dp)) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                when (style) {
                    BackgroundStyle.MINIMALE -> Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainer))
                    BackgroundStyle.CERCHI -> Brush.linearGradient(
                        listOf(Color(0xFF1D2B64), Color(0xFF3A1C71), Color(0xFF0E4D45)))
                    BackgroundStyle.TECH -> Brush.verticalGradient(
                        listOf(Color(0xFF02040F), Color(0xFF0A1B4D)))
                    BackgroundStyle.PS2NERD -> Brush.radialGradient(
                        listOf(Color(0xFF12307E), Color(0xFF02040F)))
                }
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            when (style) {
                BackgroundStyle.MINIMALE -> {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.9f),
                        topLeft = Offset(size.width * 0.15f, size.height * 0.25f),
                        size = Size(size.width * 0.7f, size.height * 0.22f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.7f),
                        topLeft = Offset(size.width * 0.15f, size.height * 0.58f),
                        size = Size(size.width * 0.5f, size.height * 0.22f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }
                BackgroundStyle.CERCHI -> {
                    drawCircle(Color(0xFF4D7CFE).copy(alpha = 0.75f), size.width * 0.34f,
                        Offset(size.width * 0.24f, size.height * 0.38f))
                    drawCircle(Color(0xFFB388FF).copy(alpha = 0.70f), size.width * 0.38f,
                        Offset(size.width * 0.80f, size.height * 0.68f))
                    drawCircle(Color(0xFF2EE6A8).copy(alpha = 0.60f), size.width * 0.27f,
                        Offset(size.width * 0.56f, size.height * 0.14f))
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.28f),
                        topLeft = Offset(size.width * 0.14f, size.height * 0.30f),
                        size = Size(size.width * 0.72f, size.height * 0.42f),
                        cornerRadius = CornerRadius(10f, 10f),
                    )
                }
                BackgroundStyle.TECH -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF4D7CFE).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.45f),
                            radius = size.width * 0.55f,
                        ),
                        radius = size.width * 0.55f,
                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                    )
                    val horizon = size.height * 0.84f
                    val towerColors = listOf(
                        Color(0xFF4D7CFE), Color(0xFFB388FF), Color(0xFF2EE6A8), Color(0xFF4DD0E1))
                    listOf(0.16f to 0.42f, 0.38f to 0.72f, 0.60f to 0.52f, 0.82f to 0.64f)
                        .forEachIndexed { i, (x, hgt) ->
                            val tw = size.width * 0.15f
                            val x0 = size.width * x - tw / 2
                            val yTop = horizon - size.height * hgt
                            val dx = tw * 0.42f; val dy = -tw * 0.32f
                            val color = towerColors[i % towerColors.size]
                            val front = Path().apply {
                                moveTo(x0, horizon); lineTo(x0, yTop)
                                lineTo(x0 + tw, yTop); lineTo(x0 + tw, horizon); close()
                            }
                            val top = Path().apply {
                                moveTo(x0, yTop); lineTo(x0 + dx, yTop + dy)
                                lineTo(x0 + tw + dx, yTop + dy); lineTo(x0 + tw, yTop); close()
                            }
                            val side = Path().apply {
                                moveTo(x0 + tw, yTop); lineTo(x0 + tw + dx, yTop + dy)
                                lineTo(x0 + tw + dx, horizon + dy); lineTo(x0 + tw, horizon); close()
                            }
                            drawPath(front, Brush.verticalGradient(
                                listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0.22f)),
                                startY = yTop, endY = horizon))
                            drawPath(side, color.copy(alpha = 0.30f))
                            drawPath(top, Color.White.copy(alpha = 0.55f))
                            drawPath(front, Color.White.copy(alpha = 0.85f), style = Stroke(1.4f))
                            drawPath(top, Color.White.copy(alpha = 0.9f), style = Stroke(1.4f))
                        }
                    for (i in 0 until 16) {
                        drawCircle(Color.White.copy(alpha = 0.85f), 1.6f,
                            Offset(size.width * ((i * 37) % 100) / 100f,
                                size.height * ((i * 53) % 75) / 100f))
                    }
                }
                BackgroundStyle.PS2NERD -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.56f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.85f),
                                Color(0xFF4D7CFE).copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(cx, cy), radius = size.width * 0.42f),
                        radius = size.width * 0.42f, center = Offset(cx, cy))
                    val ringColors = listOf(
                        Color(0xFF4D7CFE), Color(0xFFB388FF),
                        Color(0xFF2EE6A8), Color(0xFF4DD0E1))
                    for (ring in 0..2) {
                        val r = size.width * (0.16f + ring * 0.13f)
                        drawOval(
                            color = ringColors[ring].copy(alpha = 0.75f),
                            topLeft = Offset(cx - r, cy - r * 0.42f),
                            size = Size(r * 2f, r * 0.84f),
                            style = Stroke(1.4f))
                        val count = 6 + ring * 4
                        for (i in 0 until count) {
                            val a = i.toFloat() / count * 2f * PI.toFloat() + ring * 0.4f
                            val bx = cx + cos(a) * r
                            val by = cy + sin(a) * r * 0.42f
                            val tw = size.width * 0.055f
                            val th = size.height * (0.52f - ring * 0.13f) *
                                (0.75f + ((i * 37) % 10) / 40f)
                            val color = ringColors[(i + ring) % ringColors.size]
                            val front = Path().apply {
                                moveTo(bx - tw / 2, by); lineTo(bx - tw / 2, by - th)
                                lineTo(bx + tw / 2, by - th); lineTo(bx + tw / 2, by); close()
                            }
                            drawPath(front, Brush.verticalGradient(
                                listOf(color.copy(alpha = 0.80f), color.copy(alpha = 0.20f)),
                                startY = by - th, endY = by))
                            drawPath(front, Color.White.copy(alpha = 0.85f), style = Stroke(1.1f))
                        }
                    }
                    val tw = size.width * 0.07f
                    val th = size.height * 0.72f
                    val front = Path().apply {
                        moveTo(cx - tw / 2, cy); lineTo(cx - tw / 2, cy - th)
                        lineTo(cx + tw / 2, cy - th); lineTo(cx + tw / 2, cy); close()
                    }
                    drawPath(front, Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.95f),
                            Color(0xFF4D7CFE).copy(alpha = 0.35f)),
                        startY = cy - th, endY = cy))
                    drawPath(front, Color.White, style = Stroke(1.4f))
                    for (i in 0 until 14) {
                        drawCircle(Color.White.copy(alpha = 0.85f), 1.5f,
                            Offset(size.width * ((i * 41) % 100) / 100f,
                                size.height * ((i * 59) % 70) / 100f))
                    }
                }
            }
        }
    }
}


/** Logica pura del pannello rapido (testabile JVM), come KaraokeLibera. */
object QuickPanelLogic {
    const val HINT_KEY = "quick_panel_hint_seen"
    const val DISMISS_DRAG_PX = 260f
    val themeOrder: List<ThemeMode> = listOf(
        ThemeMode.CHIARO, ThemeMode.SCURO, ThemeMode.SISTEMA)
    fun shouldShowHint(seen: Boolean): Boolean = !seen
    fun shouldDismissOnDrag(offsetPx: Float): Boolean =
        offsetPx > DISMISS_DRAG_PX
    fun shortBackgroundLabel(style: BackgroundStyle): String =
        when (style) {
            BackgroundStyle.MINIMALE -> "Minimale"
            BackgroundStyle.CERCHI -> "Cerchi"
            BackgroundStyle.TECH -> "Tech"
            BackgroundStyle.PS2NERD -> "PS2"
        }
}

/**
 * Pannello rapido AudioLibera: pressione lunga sull'ingranaggio in
 * intestazione. Tema, animazioni e sfondo con effetto immediato
 * restando nell'editor: waveform, riproduzione e registrazione non
 * vengono toccate. Chiusura: tocco fuori, trascino in giù
 * dall'impugnatura, Indietro (gestito dal chiamante).
 */
@Composable
fun QuickPanelSheet(
    visible: Boolean,
    themeMode: ThemeMode, onThemeMode: (ThemeMode) -> Unit,
    motionEnabled: Boolean, onMotionEnabled: (Boolean) -> Unit,
    motionStyle: MotionStyle, onMotionStyle: (MotionStyle) -> Unit,
    background: BackgroundStyle, onBackground: (BackgroundStyle) -> Unit,
    onOpenAppearance: () -> Unit,
    onDismiss: () -> Unit,
) {
    val motionOn = LocalSuiteMotionEnabled.current
    val tokens = rememberMotionTokens()
    var dragY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(visible) { if (!visible) dragY = 0f }
    AnimatedVisibility(
        visible = visible,
        enter = if (motionOn) fadeIn(tokens.softSpring) else EnterTransition.None,
        exit = if (motionOn) fadeOut(tokens.softSpring) else ExitTransition.None,
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDismiss() }
            )
            AnimatedVisibility(
                visible = visible,
                enter = if (motionOn) slideInVertically(
                    animationSpec = tokens.slideSpring,
                    initialOffsetY = { it },
                ) else EnterTransition.None,
                exit = if (motionOn) slideOutVertically(
                    animationSpec = tokens.slideSpring,
                    targetOffsetY = { it },
                ) else ExitTransition.None,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val bottomInset = WindowInsets.systemBars
                    .asPaddingValues().calculateBottomPadding()
                Column(
                    Modifier.fillMaxWidth()
                        .graphicsLayer { translationY = dragY.coerceAtLeast(0f) }
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(MaterialTheme.colorScheme
                            .surfaceContainerLow.copy(alpha = 0.97f))
                        .border(1.dp, MaterialTheme.colorScheme
                            .outlineVariant.copy(alpha = 0.6f),
                            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .padding(start = 20.dp, end = 20.dp, top = 10.dp,
                            bottom = bottomInset + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (QuickPanelLogic.shouldDismissOnDrag(dragY))
                                            onDismiss()
                                        dragY = 0f
                                    },
                                    onDragCancel = { dragY = 0f },
                                ) { change, dragAmount ->
                                    change.consume()
                                    dragY = (dragY + dragAmount).coerceAtLeast(0f)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(width = 44.dp, height = 5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme
                                    .onSurfaceVariant.copy(alpha = 0.45f))
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Pannello rapido",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Start))
                        Text("Le scelte frequenti, senza entrare in Aspetto",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Start))
                    }
                    Text("Tema", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickPanelLogic.themeOrder.forEach { mode ->
                            SuiteFilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeMode(mode) },
                                label = { Text(mode.label, maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Animazioni",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        Switch(checked = motionEnabled, onCheckedChange = onMotionEnabled)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MotionStyle.entries.forEach { style ->
                            SuiteFilterChip(
                                selected = motionStyle == style,
                                onClick = { onMotionStyle(style) },
                                enabled = motionEnabled,
                                label = { Text(style.label, maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Text("Sfondo", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackgroundStyle.entries.forEach { style ->
                            val selected = background == style
                            Column(
                                Modifier.weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        if (selected) 2.5.dp else 1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(16.dp))
                                    .suiteClickable { onBackground(style) }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BackgroundPreview(style,
                                    Modifier.fillMaxWidth().height(44.dp))
                                Text(
                                    (if (selected) "✓ " else "") +
                                        QuickPanelLogic.shortBackgroundLabel(style),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else null,
                                    maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    SuiteTextButton(
                        onClick = onOpenAppearance,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Apri Aspetto completo  ›",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
