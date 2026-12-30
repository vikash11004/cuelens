package app.cuelens.feature

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cuelens.PromptModel
import app.cuelens.connectivity.*
import app.cuelens.domain.*
import app.cuelens.engine.camera.*
import java.security.MessageDigest

// Used only after the operator grants the combined camera permission to share a reading cue.
internal fun scriptMark(text: String) = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())
    .joinToString("") { "%02x".format(it) }

internal fun options(ui: CameraUi, take: TakeState) = ui.lens?.modes.orEmpty()
    .filter { it !in ui.rejected && (it !in take.slow || it == ui.mode) }.take(128)

private class StudioCamera(
    private val engine: CameraEngine,
    private val prompts: PromptModel?,
    private val sound: () -> Boolean,
    private val permission: () -> Boolean,
    private val panel: () -> Boolean
) : CameraPort {
    private var remoteTake = -1L
    private var savedText: String? = null
    private var mark = ""
    private var previousModes: List<VideoMode>? = null
    private var labels = emptyList<String>()

    override fun observe(authorized: Boolean, now: Long): CameraReport {
        val ui = engine.state.value
        val take = engine.writer.state.value
        val audio = sound()
        val standby = when {
            panel() || take.preserving -> Standby.Busy
            ui.mode == null || !ui.streaming || ui.mode in ui.rejected -> Standby.Preparing
            audio && (!permission() || take.muted) -> Standby.Microphone
            take.hot -> Standby.Hot
            take.batteryCritical -> Standby.Battery
            take.free == null || ui.mode.space(take.free, audio, take.throughput) == SpaceLevel.Stop ||
                take.publication == Publication.Pending -> Standby.Storage
            else -> Standby.Ready
        }
        val modes = options(ui, take)
        if (modes != previousModes) {
            previousModes = modes
            labels = modes.map { mode ->
                val fps = mode.rate.toString().replace('–', '-')
                "${mode.width}x${mode.height} / $fps fps / ${mode.codec.label} / ${mode.bitrate / 1000} kbps"
            }
        }
        val outcome = when (take.publication) {
            Publication.Saved -> if (take.issue == null) Outcome.Saved else Outcome.Check
            Publication.BelowTarget, Publication.MissingAudio, Publication.UnexpectedFormat -> Outcome.Check
            null -> if (take.issue == null || take.stage != Stage.Idle) Outcome.None else Outcome.Failed
            else -> Outcome.Failed
        }
        val cue = prompts.takeIf { authorized }
        if (savedText !== cue?.script?.content) {
            savedText = cue?.script?.content
            mark = savedText?.let(::scriptMark).orEmpty()
        }
        val age = if (take.stage == Stage.Recording) (now - take.sampleMs).coerceIn(0, 750) else 0L
        return CameraReport(
            stage = take.stage, standby = standby, take = take.number, deadline = take.deadlineMs,
            elapsed = take.elapsedMs + age, battery = take.batteryPercent, free = take.free ?: -1,
            thermal = take.thermal, pauseEnabled = !take.changingPause && (!take.pauseFailed || take.stage == Stage.Paused),
            pauseFailed = take.pauseFailed, sound = audio, outcome = outcome, quality = modes.indexOf(ui.mode),
            modes = labels, combined = prompts != null, word = cue?.reader?.word ?: 0.0,
            speed = cue?.style?.wpm ?: 0, scrolling = cue?.reader?.playing == true, script = mark,
            front = ui.lens?.front == true
        )
    }

    override fun execute(order: Order, authorized: () -> Boolean): Boolean {
        val writer = engine.writer
        val ui = engine.state.value
        val before = writer.state.value
        return when (order.action) {
            Action.Stop -> { writer.stop(); writer.state.value.stage != before.stage }
            Action.Pause, Action.Resume -> writer.changePause(order.action == Action.Pause)
            Action.Quality -> {
                val mode = options(ui, before).getOrNull(order.argument.toInt()) ?: return false
                val lens = ui.lens ?: return false
                if (mode == ui.mode) return true
                engine.select(lens, mode)
                if (engine.state.value.mode != mode && ui.mode != null) engine.select(lens, ui.mode)
                engine.state.value.mode == mode
            }
            Action.Start, Action.Retake -> {
                if (order.action == Action.Retake) prompts?.chapter(0)
                engine.record(sound(), order.argument.toInt(), authorized)
                val take = writer.state.value
                remoteTake = take.number
                take.number != before.number && take.stage != Stage.Idle
            }
            Action.Style -> {
                val model = prompts ?: return false
                val style = try { Snapshot.decodeStyle(order.argument) } catch (_: Exception) { return false }
                model.configure(style.copy(volume = model.style.volume, brightness = model.style.brightness))
                true
            }
            Action.End -> false // Handled by the transport after acknowledging the command.
        }
    }

    override fun cancelCountdown() {
        val take = engine.writer.state.value
        if (take.number == remoteTake && take.stage == Stage.Countdown) engine.writer.stop()
    }
}

@Composable
internal fun BindStudioCamera(studio: StudioModel, engine: CameraEngine, prompts: PromptModel?,
    sound: Boolean, permission: Boolean, panel: Boolean) {
    val audio by rememberUpdatedState(sound)
    val grant by rememberUpdatedState(permission)
    val busy by rememberUpdatedState(panel)
    val camera = remember(engine, prompts) { StudioCamera(engine, prompts, { audio }, { grant }, { busy }) }
    LifecycleResumeEffect(studio, camera) {
        studio.control.attach(camera)
        onPauseOrDispose { studio.control.detach(camera) }
    }
    val control by studio.control.state.collectAsStateWithLifecycle()
    val window = LocalActivity.current?.window
    DisposableEffect(window, control.armed) {
        val keep = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val add = control.armed && window != null && window.attributes.flags and keep == 0
        if (add) window.addFlags(keep)
        onDispose { if (add) window.clearFlags(keep) }
    }
}
