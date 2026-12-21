package com.davide.audiolibera.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davide.audiolibera.audio.PcmAudio
import com.davide.audiolibera.audio.TimeRange
import com.davide.audiolibera.audio.fmtTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Modalità tocco waveform: dichiarata in UI con toggle ben visibile. */
enum class WaveMode { CURSORE, SELEZIONE }

/**
 * Pannello waveform OPACO (niente trasparenze, richiesta Davide).
 * Gesture v1.1 (fix "non posso selezionare un punto esatto"):
 * - Righello (striscia in alto): tocco/trascina = cursore/seek, anche in play.
 * - Modalità Cursore: tocco/trascina sull'onda = cursore/seek immediato.
 * - Modalità Selezione: trascina sull'onda = crea selezione; tocco breve =
 *   cursore; maniglie trascinabili ai bordi selezione.
 * - Trascinare il playhead = scrubbing con tempo mostrato.
 * - Due dita: pinch zoom + pan. Mouse: hover mostra tempo, tasto destro menu.
 */
@Composable
fun WaveformPanel(
    audio: PcmAudio,
    viewStart: Int, viewFrames: Int,
    selStart: Int, selEnd: Int,
    playhead: Int,
    clipZones: List<TimeRange>,
    dark: Boolean,
    mode: WaveMode,
    onViewChange: (Int, Int) -> Unit,
    onSeek: (Int) -> Unit,
    onSelectionChange: (Int, Int) -> Unit,
    onContextMenu: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val bg = if (dark) Color(0xFF0A0E18) else Color(0xFF10182B)
    val wave = Color(0xFF6EE7A8)
    val waveDim = Color(0xFF2E7D5B)
    val grid = Color(0xFF33415E)
    val textColor = Color(0xFFE8EEF9)
    val selColor = Color(0xFF4D7CFE)
    val measurer = rememberTextMeasurer()
    // Stato aggiornato senza riavviare il gesto: pinch fluido ancorato
    // al punto tra le dita (v1.2.3, richiesta Davide).
    val curViewStart by rememberUpdatedState(viewStart)
    val curViewFrames by rememberUpdatedState(viewFrames)
    var hoverFrame by remember { mutableStateOf<Int?>(null) }
    var scrubFrame by remember { mutableStateOf<Int?>(null) }

    val peaks = remember(audio, viewStart, viewFrames) {
        val cols = 900
        val minV = FloatArray(cols) { 1f }; val maxV = FloatArray(cols) { -1f }
        val clipCol = BooleanArray(cols)
        val framesPerCol = max(1, viewFrames / cols)
        for (col in 0 until cols) {
            val start = viewStart + col * framesPerCol
            if (start >= audio.frames) { minV[col] = 0f; maxV[col] = 0f; continue }
            val end = min(audio.frames, start + framesPerCol)
            val step = max(1, (end - start) / 2000)
            var mn = 1f; var mx = -1f
            var f = start
            while (f < end) {
                for (c in 0 until audio.channels) {
                    val v = audio.data[f * audio.channels + c]
                    if (v < mn) mn = v; if (v > mx) mx = v
                }
                f += step
            }
            minV[col] = if (mn == 1f) 0f else mn
            maxV[col] = if (mx == -1f) 0f else mx
        }
        for (z in clipZones) {
            if (z.endFrame < viewStart || z.startFrame > viewStart + viewFrames) continue
            val c0 = ((z.startFrame - viewStart).toFloat() / viewFrames * cols).toInt()
            val c1 = ((z.endFrame - viewStart).toFloat() / viewFrames * cols).toInt()
            for (c in max(0, c0)..min(cols - 1, max(c0, c1))) clipCol[c] = true
        }
        Triple(minV, maxV, clipCol)
    }

    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)) {
        Canvas(
            Modifier.fillMaxWidth().height(240.dp)
                .pointerInput(audio, mode) {
                    val rulerPx = 30.dp.toPx()
                    var vStart = curViewStart
                    var vFrames = curViewFrames
                    fun frameAt(x: Float): Int =
                        (vStart + (x / size.width * vFrames).roundToInt())
                            .coerceIn(0, audio.frames)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Tasto destro mouse: menu contestuale al punto toccato.
                        if (currentEvent.buttons.isSecondaryPressed) {
                            onContextMenu(frameAt(down.position.x))
                            down.consume()
                            return@awaitEachGesture
                        }
                        val startPos = down.position
                        val startFrame = frameAt(startPos.x)
                        val onRuler = startPos.y < rulerPx
                        val playheadX = (playhead - vStart).toFloat() / vFrames * size.width
                        val nearPlayhead = abs(startPos.x - playheadX) < 24.dp.toPx()
                        val selStartX = (selStart - vStart).toFloat() / vFrames * size.width
                        val selEndX = (selEnd - vStart).toFloat() / vFrames * size.width
                        val nearStartHandle = selEnd > selStart &&
                            abs(startPos.x - selStartX) < 24.dp.toPx()
                        val nearEndHandle = selEnd > selStart &&
                            abs(startPos.x - selEndX) < 24.dp.toPx()
                        var dragged = false
                        var pinch = false
                        var prevCentroid: Offset? = null
                        var prevDist = 0f
                        // Azione immediata al tocco: cursore/seek nelle zone giuste.
                        if (onRuler || nearPlayhead || mode == WaveMode.CURSORE) {
                            onSeek(startFrame)
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                // Pinch zoom + pan a due dita.
                                pinch = true
                                val c = Offset(
                                    (pressed[0].position.x + pressed[1].position.x) / 2,
                                    (pressed[0].position.y + pressed[1].position.y) / 2)
                                val dist = (pressed[0].position - pressed[1].position)
                                    .getDistance()
                                val pc = prevCentroid
                                if (pc != null && prevDist > 0f && dist > 0f) {
                                    val zoom = dist / prevDist
                                    var newFrames = (vFrames / zoom).roundToInt()
                                        .coerceIn(audio.sampleRate / 20, max(audio.frames, 1))
                                    // Ancora: il frame sotto il centroide resta
                                    // sotto il centroide; pan col centroide.
                                    val centerFrame = vStart +
                                        (pc.x / size.width * vFrames).toInt()
                                    var newStart = centerFrame -
                                        (c.x / size.width * newFrames).toInt()
                                    newStart = newStart.coerceIn(0,
                                        max(0, audio.frames - newFrames))
                                    if (newStart != vStart || newFrames != vFrames) {
                                        vStart = newStart; vFrames = newFrames
                                        onViewChange(newStart, newFrames)
                                    }
                                }
                                prevCentroid = c; prevDist = dist
                                pressed.forEach { it.consume() }
                                continue
                            }
                            val change = event.changes.firstOrNull() ?: break
                            if (change.changedToUp()) {
                                if (!dragged && !pinch && mode == WaveMode.SELEZIONE &&
                                    !onRuler && !nearStartHandle && !nearEndHandle) {
                                    onSeek(startFrame) // tocco breve = cursore
                                }
                                scrubFrame = null
                                break
                            }
                            if (change.positionChanged()) {
                                val dx = change.position.x - startPos.x
                                val dy = change.position.y - startPos.y
                                // v1.2.1: trascinamento verticale dominante
                                // = scroll della pagina, non consumare.
                                if (!pinch && !onRuler && !nearStartHandle &&
                                    !nearEndHandle && abs(dy) > 24f &&
                                    abs(dy) > abs(dx) * 1.5f) {
                                    scrubFrame = null
                                    return@awaitEachGesture
                                }
                                if (abs(dx) > 6f) dragged = true
                                val f = frameAt(change.position.x)
                                when {
                                    pinch -> {}
                                    onRuler || nearPlayhead || mode == WaveMode.CURSORE -> {
                                        scrubFrame = f; onSeek(f)
                                    }
                                    nearStartHandle ->
                                        onSelectionChange(min(f, selEnd - 1).coerceAtLeast(0), selEnd)
                                    nearEndHandle ->
                                        onSelectionChange(selStart, max(f, selStart + 1)
                                            .coerceAtMost(audio.frames))
                                    mode == WaveMode.SELEZIONE && dragged ->
                                        onSelectionChange(min(startFrame, f), max(startFrame, f))
                                }
                                change.consume()
                            }
                        }
                    }
                }
                .pointerInput(audio, viewStart, viewFrames) {
                    // Hover mouse (desktop): tempo sotto il puntatore.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Move ||
                                event.type == PointerEventType.Enter) {
                                val pos = event.changes.firstOrNull()?.position
                                hoverFrame = pos?.let {
                                    (viewStart + (it.x / size.width * viewFrames)
                                        .roundToInt()).coerceIn(0, audio.frames)
                                }
                            } else if (event.type == PointerEventType.Exit) {
                                hoverFrame = null
                            }
                        }
                    }
                }
        ) {
            val w = size.width; val h = size.height
            val rulerH = 30.dp.toPx(); val waveTop = rulerH; val waveH = h - rulerH - 8f
            val midY = waveTop + waveH / 2
            for ((db, frac) in listOf(0 to 1f, -6 to 0.5f, -12 to 0.25f, -24 to 0.063f)) {
                for (sign in intArrayOf(1, -1)) {
                    val y = midY - sign * frac * waveH / 2
                    drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }
                val label = measurer.measure("$db dB",
                    TextStyle(color = textColor, fontSize = 9.sp))
                drawText(label, topLeft = Offset(4f, midY - frac * waveH / 2 - 6f))
            }
            drawLine(grid, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.5f)
            if (selEnd > selStart) {
                val x0 = (selStart - viewStart).toFloat() / viewFrames * w
                val x1 = (selEnd - viewStart).toFloat() / viewFrames * w
                drawRect(selColor.copy(alpha = 0.30f),
                    topLeft = Offset(max(0f, x0), waveTop),
                    size = Size(min(w, x1) - max(0f, x0), waveH))
                for (hx in listOf(x0, x1)) {
                    drawLine(selColor, Offset(hx, waveTop),
                        Offset(hx, waveTop + waveH), strokeWidth = 4f)
                    drawCircle(selColor, radius = 13f,
                        center = Offset(hx, waveTop + waveH / 2))
                    drawCircle(Color.White, radius = 5f,
                        center = Offset(hx, waveTop + waveH / 2))
                }
            }
            val (minV, maxV, clipCol) = peaks
            val cols = minV.size
            val colW = w / cols
            for (col in 0 until cols) {
                val x = col * colW
                val yTop = midY - maxV[col].coerceIn(-1.2f, 1.2f) * waveH / 2
                val yBot = midY - minV[col].coerceIn(-1.2f, 1.2f) * waveH / 2
                val inSel = selEnd > selStart &&
                    viewStart + col * viewFrames / cols in selStart until selEnd
                drawLine(
                    when {
                        clipCol[col] -> Color(0xFFFF5252)
                        inSel -> wave
                        else -> waveDim
                    },
                    Offset(x, yTop), Offset(x, max(yBot, yTop + 1f)),
                    strokeWidth = max(1f, colW))
            }
            // Righello tempi (zona seek dichiarata)
            drawRect(Color(0xFF16223D), topLeft = Offset(0f, 0f),
                size = Size(w, rulerH))
            val viewSec = viewFrames.toDouble() / audio.sampleRate
            val stepSec = when {
                viewSec > 120 -> 30.0; viewSec > 60 -> 10.0; viewSec > 20 -> 5.0
                viewSec > 10 -> 2.0; viewSec > 4 -> 1.0; viewSec > 1.5 -> 0.5
                viewSec > 0.6 -> 0.2; viewSec > 0.25 -> 0.1; else -> 0.05
            }
            var t = (viewStart.toDouble() / audio.sampleRate / stepSec)
                .toInt() * stepSec
            while (t < (viewStart + viewFrames).toDouble() / audio.sampleRate) {
                val frame = (t * audio.sampleRate).roundToInt()
                val x = (frame - viewStart).toFloat() / viewFrames * w
                if (x in 0f..w) {
                    drawLine(grid, Offset(x, rulerH - 9f), Offset(x, rulerH),
                        strokeWidth = 1.5f)
                    val label = measurer.measure(fmtTime(t),
                        TextStyle(color = textColor, fontSize = 10.sp))
                    drawText(label, topLeft = Offset(x + 3f, 6f))
                }
                t += stepSec
            }
            // Hover mouse
            hoverFrame?.let { hf ->
                val hx = (hf - viewStart).toFloat() / viewFrames * w
                if (hx in 0f..w) {
                    drawLine(Color(0xFF8FA3C8), Offset(hx, waveTop),
                        Offset(hx, waveTop + waveH), strokeWidth = 1.5f)
                    val label = measurer.measure(
                        fmtTime(hf.toDouble() / audio.sampleRate),
                        TextStyle(color = Color.White, fontSize = 11.sp))
                    drawRect(Color(0xFF22304F),
                        topLeft = Offset(min(hx + 6f, w - 90f), waveTop + 4f),
                        size = Size(86f, 22f))
                    drawText(label, topLeft = Offset(min(hx + 10f, w - 86f),
                        waveTop + 6f))
                }
            }
            // Playhead / cursore
            val px = (playhead - viewStart).toFloat() / viewFrames * w
            if (px in -2f..w + 2f) {
                drawLine(Color.White, Offset(px, waveTop),
                    Offset(px, waveTop + waveH), strokeWidth = 3f)
                drawCircle(Color.White, radius = 8f,
                    center = Offset(px, waveTop + 9f))
                drawCircle(Color(0xFF10182B), radius = 3.5f,
                    center = Offset(px, waveTop + 9f))
            }
            // Tempo durante scrubbing
            scrubFrame?.let { sf ->
                val label = measurer.measure(
                    "▶ " + fmtTime(sf.toDouble() / audio.sampleRate),
                    TextStyle(color = Color.White, fontSize = 14.sp))
                drawRect(Color(0xFF22304F), topLeft = Offset(w / 2 - 60f, waveTop + 10f),
                    size = Size(120f, 30f))
                drawText(label, topLeft = Offset(w / 2 - 52f, waveTop + 14f))
            }
        }
    }
}

/** Minimappa overview opaca: tap/drag sposta la vista. */
@Composable
fun Minimap(audio: PcmAudio, viewStart: Int, viewFrames: Int,
            selStart: Int, selEnd: Int, playhead: Int,
            onViewChange: (Int, Int) -> Unit, modifier: Modifier = Modifier) {
    val peaks = remember(audio) {
        val cols = 600
        val mx = FloatArray(cols)
        val per = max(1, audio.frames / cols)
        for (col in 0 until cols) {
            val start = col * per
            if (start >= audio.frames) break
            val end = min(audio.frames, start + per)
            val step = max(1, (end - start) / 1000)
            var m = 0f; var f = start
            while (f < end) {
                for (c in 0 until audio.channels)
                    m = max(m, abs(audio.data[f * audio.channels + c]))
                f += step
            }
            mx[col] = m
        }
        mx
    }
    Canvas(
        modifier.fillMaxWidth().height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0A0E18))
            .pointerInput(audio, viewFrames) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun move(x: Float) {
                        val center = (x / size.width * audio.frames).roundToInt()
                        onViewChange(
                            (center - viewFrames / 2).coerceIn(0,
                                max(0, audio.frames - viewFrames)), viewFrames)
                    }
                    move(down.position.x)
                    val startPos = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.changedToUp()) break
                        if (change.positionChanged()) {
                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if (abs(dy) > 24f && abs(dy) > abs(dx) * 1.5f)
                                return@awaitEachGesture // scroll pagina
                            move(change.position.x); change.consume()
                        }
                    }
                }
            }
    ) {
        val w = size.width; val h = size.height; val mid = h / 2
        val cols = peaks.size; val colW = w / cols
        for (col in 0 until cols) {
            val amp = peaks[col].coerceIn(0f, 1f) * (h / 2 - 3f)
            drawLine(Color(0xFF2E7D5B), Offset(col * colW, mid - amp),
                Offset(col * colW, mid + amp), strokeWidth = max(1f, colW))
        }
        if (selEnd > selStart && audio.frames > 0) {
            val x0 = selStart.toFloat() / audio.frames * w
            val x1 = selEnd.toFloat() / audio.frames * w
            drawRect(Color(0xFF4D7CFE).copy(alpha = 0.35f),
                topLeft = Offset(x0, 0f), size = Size(max(2f, x1 - x0), h))
        }
        if (audio.frames > 0) {
            val vx = viewStart.toFloat() / audio.frames * w
            val vw = viewFrames.toFloat() / audio.frames * w
            drawRect(Color.White, topLeft = Offset(vx, 1f),
                size = Size(max(6f, vw), h - 2f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            val px = playhead.toFloat() / audio.frames * w
            drawLine(Color.White, Offset(px, 0f), Offset(px, h), strokeWidth = 2f)
        }
    }
}
