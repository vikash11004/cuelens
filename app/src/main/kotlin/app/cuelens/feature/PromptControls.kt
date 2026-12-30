package app.cuelens.feature

import android.view.KeyEvent
import androidx.compose.ui.graphics.luminance
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import app.cuelens.core.glass
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.cuelens.*
import app.cuelens.R
import app.cuelens.core.Space
import app.cuelens.domain.Stage
import android.view.Choreographer
import kotlin.math.roundToInt

@Composable
internal fun PromptSession(model: PromptModel, stage: Stage = Stage.Idle, controls: Boolean = true,
    followSpeed: Int? = null) {
    val reader = model.reader
    val activity = LocalActivity.current as MainActivity
    val brightness = model.style.brightness
    val active by rememberUpdatedState(controls)
    val current by rememberUpdatedState(stage)
    val speed by rememberUpdatedState(followSpeed)
    LaunchedEffect(reader) { model.used() }
    LaunchedEffect(reader, stage) { reader.sync(stage) }
    LifecycleResumeEffect(reader, activity) {
        val window = activity.window
        val old = window.attributes.screenBrightness
        val keep = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val already = window.attributes.flags and keep != 0
        window.addFlags(keep)
        fun applyLight() {
            window.attributes = window.attributes.apply {
                val light = model.style.brightness
                screenBrightness = if (light == 0) old else light / 100f
            }
        }
        applyLight()
        activity.readerKey = { event ->
            val code = event.keyCode
            val volume = code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
            val toggle = code == KeyEvent.KEYCODE_SPACE || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_VOLUME_UP
            val restart = code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_MOVE_HOME
            val jump = when (code) {
                KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_NEXT -> 5
                KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> -5
                else -> 0
            }
            val consume = active && (current == Stage.Idle || current == Stage.Recording) &&
                (!volume || model.style.volume) && (toggle || restart || jump != 0)
            if (consume && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                when {
                    toggle -> reader.toggle(model.style.seconds)
                    restart -> { reader.pause(); reader.seek(0.0) }
                    else -> reader.seek(reader.word + jump)
                }
                model.checkpoint()
            }
            consume
        }
        activity.readerLight = ::applyLight
        onPauseOrDispose {
            reader.pause()
            model.checkpoint()
            activity.readerKey = null
            activity.readerLight = null
            if (!already) window.clearFlags(keep)
            window.attributes = window.attributes.apply { screenBrightness = old }
        }
    }
    LaunchedEffect(brightness) { activity.readerLight?.invoke() }
    val advancing = reader.playing || reader.countdown > 0
    // Use the display frame timestamp even when Compose animations are disabled or
    // running on a test clock. No layout or disk operations on the frame path.
    DisposableEffect(reader, advancing) {
        val display = Choreographer.getInstance()
        val callback = object : Choreographer.FrameCallback {
            var checkpointAt = 0L
            override fun doFrame(time: Long) {
                reader.frame(time, speed ?: model.style.wpm)
                if (checkpointAt == 0L) checkpointAt = time + 2_000_000_000L
                if (time >= checkpointAt) {
                    model.checkpoint()
                    checkpointAt = time + 2_000_000_000L
                }
                if (reader.playing || reader.countdown > 0) display.postFrameCallback(this)
            }
        }
        if (advancing) display.postFrameCallback(callback) else model.checkpoint()
        onDispose { display.removeFrameCallback(callback) }
    }
}

@Composable
internal fun PromptControls(model: PromptModel, stage: Stage, followSpeed: Int? = null,
    resync: (() -> Unit)? = null, edit: () -> Unit) {
    var chapters by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val reader = model.reader
    val ready = stage == Stage.Idle || stage == Stage.Recording
    val percent by remember(reader) { derivedStateOf { (reader.clockProgress() * 100).toInt() } }
    val action = when {
        reader.countdown > 0 -> R.string.cancel
        reader.playing -> R.string.pause_prompt
        percent in 1..99 -> R.string.resume_prompt
        else -> R.string.play_prompt
    }
    Column(Modifier.glass().padding(horizontal = 10.dp, vertical = 4.dp)) {
        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            FilledTonalButton(onClick = { reader.toggle(model.style.seconds) }, enabled = ready,
                contentPadding = PaddingValues(horizontal = 12.dp)) { Text(stringResource(action)) }
            val restart = stringResource(R.string.restart_prompt)
            IconButton(onClick = { reader.pause(); reader.seek(0.0); model.checkpoint() },
                enabled = ready, modifier = Modifier.semantics { contentDescription = restart }) { Icon(painterResource(R.drawable.rewind), null) }
            if (stage == Stage.Recording && resync != null && reader.manual) {
                TextButton(onClick = resync) { Text(stringResource(R.string.follow_camera)) }
            }
            if (stage == Stage.Recording && followSpeed != null) {
                Text("$followSpeed WPM", style = MaterialTheme.typography.bodyMedium)
            } else if (stage == Stage.Recording) {
                val speed = model.style.wpm
                IconButton(onClick = { model.configure(model.style.copy(wpm = maxOf(30, speed - 5))) },
                    enabled = speed > 30) { Text("−") }
                Text("$speed WPM", style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { model.configure(model.style.copy(wpm = minOf(360, speed + 5))) },
                    enabled = speed < 360) { Text("+") }
            } else {
                val label = stringResource(R.string.prompt_settings)
                TextButton(onClick = { reader.pause(); settings = true }, enabled = ready,
                    modifier = Modifier.semantics { contentDescription = label }) {
                    Text("${model.style.wpm} WPM ▾")
                }
            }
            Text("$percent%", style = MaterialTheme.typography.bodyMedium)
            if (model.script.organization.chapters.isNotEmpty()) TextButton(
                onClick = { reader.pause(); chapters = true }, enabled = ready
            ) { Text(stringResource(R.string.chapter_list)) }
            if (stage == Stage.Idle) TextButton(onClick = { reader.pause(); edit() }) {
                Text(stringResource(R.string.edit_prompt))
            }
        }
        if (model.failed) TextButton(onClick = model::retry) { Text(stringResource(R.string.reader_failed)) }
    }
    if (chapters) CameraPanel(R.string.chapter_list, { chapters = false }) {
        TextButton(onClick = { model.chapter(0); chapters = false }) { Text(stringResource(R.string.reading_start)) }
        model.script.organization.chapters.forEach { item ->
            TextButton(onClick = { model.chapter(item.offset); chapters = false }) { Text(item.name) }
        }
    }
    if (settings) PromptOptions(model) { settings = false }
}

private fun Reader.clockProgress() = (word / clock.count.coerceAtLeast(1)).toFloat()

@Composable
private fun PromptOptions(model: PromptModel, close: () -> Unit) {
    val s = model.style
    CameraPanel(R.string.prompt_settings, close) {
        Text(stringResource(R.string.read_time, model.words.count, model.words.duration(s.wpm)))
        Adjust(R.string.speed, s.wpm, 30..360, " WPM") { model.configure(s.copy(wpm = it)) }
        Adjust(R.string.type_size, s.size, 16..80, " sp") { model.configure(s.copy(size = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            listOf(R.string.sans, R.string.serif, R.string.mono).forEachIndexed { index, name ->
                FilterChip(s.font == index, { model.configure(s.copy(font = index)) }, { Text(stringResource(name)) })
            }
        }
        Adjust(R.string.line_gap, s.spacing, 100..200) { model.configure(s.copy(spacing = it)) }
        Adjust(R.string.read_width, s.width, 35..100) { model.configure(s.copy(width = it)) }
        Adjust(R.string.read_margin, s.margin, 0..64, " dp") { model.configure(s.copy(margin = it)) }
        Palette(R.string.ink, inkColors, s.ink, listOf(R.string.white, R.string.gold, R.string.mint, R.string.black)) {
            model.configure(s.copy(ink = it))
        }
        Palette(R.string.paper, paperColors, s.paper, listOf(R.string.black, R.string.navy, R.string.plum, R.string.cream)) {
            model.configure(s.copy(paper = it))
        }
        Adjust(R.string.opacity, s.opacity, 0..100) { model.configure(s.copy(opacity = it)) }
        Toggle(R.string.line_highlight, s.highlight) { model.configure(s.copy(highlight = it)) }
        Toggle(R.string.read_guide, s.showGuide) { model.configure(s.copy(showGuide = it)) }
        Adjust(R.string.guide_pos, s.guide, 10..90) { model.configure(s.copy(guide = it)) }
        Toggle(R.string.flip_x, s.horizontal) { model.configure(s.copy(horizontal = it)) }
        Toggle(R.string.flip_y, s.vertical) { model.configure(s.copy(vertical = it)) }
        Text(stringResource(R.string.countdown))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            listOf(0, 3, 5, 10).forEach { seconds ->
                FilterChip(s.seconds == seconds, { model.configure(s.copy(seconds = seconds)) },
                    { Text(stringResource(R.string.seconds, seconds)) })
            }
        }
        Adjust(R.string.light_prompt, s.brightness, 0..100) { model.configure(s.copy(brightness = it)) }
        Toggle(R.string.volume_prompt, s.volume) { model.configure(s.copy(volume = it)) }
        Text(stringResource(R.string.remote_help), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { model.configure(s.copy(overlay = app.cuelens.domain.Overlay())) }) {
            Text(stringResource(R.string.reset_overlay))
        }
        HorizontalDivider()
        for (slot in 1..PromptModel.PRESET_COUNT) {
            val saved = model.presets[slot]
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.preset, slot))
                TextButton(onClick = { model.savePreset(slot) }, enabled = saved != s) {
                    Text(stringResource(if (saved == s) R.string.saved_preset else R.string.save_preset))
                }
                if (saved != null) TextButton(onClick = { model.configure(saved, true) }, enabled = saved != s) {
                    Text(stringResource(R.string.load_preset))
                }
            }
        }
        if (model.failed) Text(stringResource(R.string.reader_failed))
    }
}

@Composable
private fun Adjust(label: Int, value: Int, range: IntRange, unit: String = "%", change: (Int) -> Unit) {
    val name = stringResource(label)
    Text("$name   $value$unit")
    val slider = remember(range) {
        SliderState(value.toFloat(), trackRange = range.first.toFloat()..range.last.toFloat())
    }
    LaunchedEffect(value) { slider.value = value.toFloat() }
    Slider(slider, { change(it.roundToInt()) }, Modifier.semantics { contentDescription = name })
}

@Composable
private fun Toggle(label: Int, value: Boolean, change: (Boolean) -> Unit) {
    val name = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        Switch(value, change, Modifier.semantics { contentDescription = name })
    }
}

@Composable
private fun Palette(label: Int, colors: List<androidx.compose.ui.graphics.Color>, selected: Int,
    names: List<Int>, select: (Int) -> Unit) {
    Text(stringResource(label))
    Row {
        colors.forEachIndexed { index, color ->
            val name = stringResource(names[index])
            IconButton(onClick = { select(index) }, modifier = Modifier.semantics {
                contentDescription = name
                this.selected = selected == index
            }) {
                Surface(Modifier.size(32.dp), color = color, shape = androidx.compose.foundation.shape.CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Box(contentAlignment = Alignment.Center) {
                        if (selected == index) Text("✓", color = if (color.luminance() > .5f)
                            androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White)
                    }
                }
            }
        }
    }
}
