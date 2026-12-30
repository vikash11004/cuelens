package app.cuelens.feature

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.cuelens.PromptModel
import app.cuelens.R
import app.cuelens.domain.LineMap
import app.cuelens.domain.ScriptWords
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal val inkColors = listOf(Color.White, Color(0xFFFFE179), Color(0xFF93FFDC), Color(0xFF141414))
internal val paperColors = listOf(Color.Black, Color(0xFF142339), Color(0xFF292027), Color(0xFFFFF6E2))

private class Page(text: String, words: ScriptWords, width: Int, px: Float, face: Int, spacing: Int) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = px
        typeface = when (face) {
            1 -> Typeface.SERIF
            2 -> Typeface.MONOSPACE
            else -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(0f, spacing / 100f)
        .setIncludePad(true)
        .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE).build()
    val lines = LineMap(words, layout::getLineForOffset) {
        (layout.getLineBaseline(it) + (paint.ascent() + paint.descent()) / 2)
    }
}

@Composable
internal fun PromptCanvas(model: PromptModel, modifier: Modifier) {
    val s = model.style
    val reader = model.reader
    val text = model.script.content
    val words = model.words
    if (words.count == 0) return
    val ink = inkColors[s.ink]
    val shadow = if (s.ink == 3) Color.White else Color.Black
    BoxWithConstraints(modifier.clipToBounds().background(paperColors[s.paper].copy(alpha = s.opacity / 100f))) {
        val margin = with(LocalDensity.current) { s.margin.dp.roundToPx() }
        // Fit a readable line even in a small split-screen pane, without changing the preset.
        val px = minOf(with(LocalDensity.current) { s.size.sp.toPx() },
            constraints.maxHeight / 2f, constraints.maxWidth / 3f).coerceAtLeast(1f)
        val w = (constraints.maxWidth * s.width / 100 - 2 * margin)
            .coerceIn(minOf(constraints.maxWidth, (px * 3).toInt()), constraints.maxWidth).coerceAtLeast(1)
        var failed by remember { mutableStateOf(false) }
        val page by produceState<Page?>(null, words, w, px, s.font, s.spacing) {
            failed = false
            try {
                // Keep drawing the current layout during a resize gesture. Coalesce rapid
                // width changes instead of starting a full text layout on every pointer move.
                if (value != null) delay(65)
                value = withContext(Dispatchers.Default) { Page(text, words, w, px, s.font, s.spacing) }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                value = null
                failed = true
            }
        }
        val p = page
        if (failed) Text(stringResource(R.string.layout_error), Modifier.align(Alignment.Center))
        else if (p == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
        else Canvas(Modifier.fillMaxSize().graphicsLayer { clip = true }
            .semantics {
                this.text = androidx.compose.ui.text.AnnotatedString(text)
                scrollBy { _, delta ->
                    reader.pause()
                    reader.seek(p.lines.word(p.lines.y(reader.word) + delta))
                    true
                }
            }
            .pointerInput(reader, p, s.vertical) {
                detectVerticalDragGestures(onDragStart = { reader.pause() },
                    onDragEnd = { model.checkpoint() }) { change, delta ->
                    change.consume()
                    val direction = if (s.vertical) 1 else -1
                    reader.seek(p.lines.word(p.lines.y(reader.word) + direction * delta))
                }
            }) {
            val center = p.lines.y(reader.word)
            val pad = minOf(size.height / 2, p.paint.textSize * .75f)
            val guide = (size.height * s.guide / 100f).coerceIn(pad, size.height - pad)
            val left = (size.width - p.layout.width) / 2
            val at = p.layout.getLineForVertical(center.toInt())
            val top = guide - center + p.layout.getLineTop(at)
            val bottom = guide - center + p.layout.getLineBottom(at)
            drawIntoCanvas { target ->
                val canvas = target.nativeCanvas
                canvas.save()
                canvas.scale(if (s.horizontal) -1f else 1f, if (s.vertical) -1f else 1f,
                    size.width / 2, size.height / 2)
                val brush = p.paint
                if (s.highlight) {
                    brush.color = ink.copy(alpha = .2f).toArgb()
                    canvas.drawRect(0f, top, size.width, bottom, brush)
                }
                canvas.save()
                canvas.translate(left, guide - center)
                // A contrasting outline keeps glyph edges readable even at zero panel opacity.
                brush.color = shadow.toArgb()
                brush.style = Paint.Style.STROKE
                brush.strokeWidth = maxOf(2f, brush.textSize * .085f)
                brush.strokeJoin = Paint.Join.ROUND
                p.layout.draw(canvas)
                brush.style = Paint.Style.FILL
                brush.color = ink.toArgb()
                p.layout.draw(canvas)
                canvas.restore()
                if (s.showGuide) {
                    brush.color = Color(0xFFFF626B).toArgb()
                    val mark = 8.dp.toPx()
                    canvas.drawRect(0f, guide - mark, mark, guide + mark, brush)
                    canvas.drawRect(size.width - mark, guide - mark, size.width, guide + mark, brush)
                }
                canvas.restore()
            }
        }
    }
}

@Composable
internal fun FloatingPrompt(model: PromptModel) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val w = constraints.maxWidth.coerceAtLeast(1).toFloat()
        val h = constraints.maxHeight.coerceAtLeast(1).toFloat()
        val density = LocalDensity.current
        val minW = with(density) { 184.dp.toPx() } / w
        val minH = with(density) { 136.dp.toPx() } / h
        fun adjust(delta: Offset, resize: Boolean) {
            val style = model.style
            val r = style.overlay.bounded(minW, minH)
            val next = if (resize) r.copy(width = (r.width + delta.x / w).coerceAtMost(1 - r.x),
                height = (r.height + delta.y / h).coerceAtMost(1 - r.y))
                else r.copy(x = r.x + delta.x / w, y = r.y + delta.y / h)
            model.configure(style.copy(overlay = next.bounded(minW, minH)))
        }
        val frame = model.style.overlay.bounded(minW, minH)
        Box(Modifier.absoluteOffset { IntOffset((w * frame.x).roundToInt(), (h * frame.y).roundToInt()) }
            .fillMaxWidth(frame.width).fillMaxHeight(frame.height)) {
            PromptCanvas(model, Modifier.fillMaxSize())
            for (resize in listOf(false, true)) {
                val label = stringResource(if (resize) R.string.resize_prompt else R.string.move_prompt)
                Box(Modifier.align(if (resize) Alignment.BottomEnd else Alignment.TopStart)
                    .size(48.dp).semantics { contentDescription = label }
                    .pointerInput(w, h, resize) {
                        detectDragGestures { change, delta ->
                            change.consume()
                            adjust(delta, resize)
                        }
                    }, contentAlignment = Alignment.Center) {
                    Text(if (resize) "↘" else "✥", Modifier.background(Color.Black.copy(alpha = .75f),
                        MaterialTheme.shapes.small).padding(4.dp), color = Color.White, fontSize = 18.sp)
                }
            }
        }
    }
}
