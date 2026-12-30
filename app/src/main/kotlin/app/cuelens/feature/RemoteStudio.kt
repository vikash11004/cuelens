package app.cuelens.feature

import android.os.SystemClock
import android.text.format.Formatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cuelens.core.glass
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cuelens.PromptModel
import app.cuelens.R
import app.cuelens.connectivity.*
import app.cuelens.domain.*
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun RemoteCountdown(view: RemoteView?, modifier: Modifier) {
    if (view?.camera?.stage != Stage.Countdown) return
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(40)
        }
    }
    Countdown(view.left(now), modifier)
}

// Draw via the existing Choreographer clock. Only correct a significant drift or a new take.
// A disconnected reader keeps its text and position. Rejoin against media time, excluding pauses.
@Composable
internal fun followCamera(model: PromptModel, remote: RemoteView?, sync: Int): Int? {
    val reader = model.reader
    val camera = remote?.camera
    val match = camera?.script?.isNotEmpty() == true &&
        remember(model.script.content) { scriptMark(model.script.content) } == camera.script
    var tracked by remember(reader, sync) { mutableStateOf<Pair<String, Long>?>(null) }
    var speed by remember(reader) { mutableIntStateOf(model.style.wpm) }
    var origin by remember(reader) { mutableDoubleStateOf(0.0) }
    LaunchedEffect(reader, remote, sync) {
        if (camera == null || !camera.active) {
            tracked = null
            return@LaunchedEffect
        }
        val key = remote.report.channel to camera.take
        val initial = key != tracked
        reader.sync(camera.stage)
        val now = SystemClock.elapsedRealtime()
        if (initial) {
            tracked = key
            speed = model.style.wpm
            origin = 0.0
        } else if (model.style.wpm != speed) {
            origin = reader.word - remote.duration(now) * model.style.wpm / 60000.0
            speed = model.style.wpm
        }
        val target = if (match) remote.position(now, camera.speed)
            else origin + remote.duration(now) * speed / 60000.0
        reader.follow(target, camera.stage == Stage.Recording && (!match || camera.scrolling), initial)
    }
    return camera?.speed?.takeIf { match && !reader.manual && it in 30..360 }
}

private fun CameraReport.label(authorized: Boolean) = when {
    stage == Stage.Countdown -> R.string.countdown
    stage == Stage.Starting -> R.string.waiting
    stage == Stage.Recording -> R.string.status_rec
    stage == Stage.Paused -> R.string.take_paused
    stage == Stage.Finalizing -> R.string.saving
    standby == Standby.Closed -> R.string.open_on_camera
    !authorized -> R.string.approval_needed
    standby == Standby.Storage -> R.string.low_stop
    standby == Standby.Battery -> R.string.battery_stop
    standby == Standby.Hot -> R.string.heat_stop
    standby == Standby.Microphone -> R.string.resolve_mic
    standby != Standby.Ready -> R.string.preparing_camera
    outcome == Outcome.Saved -> R.string.remote_saved
    outcome == Outcome.Check -> R.string.remote_check
    outcome == Outcome.Failed -> R.string.remote_failed
    else -> R.string.remote_ready
}

private fun timer(ms: Long) = String.format(Locale.ROOT, "%02d:%02d:%02d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60)

@Composable
internal fun RemoteBar(studio: StudioModel, model: PromptModel) {
    val control = studio.control
    val state by control.state.collectAsStateWithLifecycle()
    val link by studio.state.collectAsStateWithLifecycle()
    val view = state.view
    if (view == null || link.phase != Phase.Online) {
        Text(stringResource(if (link.phase == Phase.Online) R.string.wait_camera else R.string.lost_camera),
            modifier = Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.primary)
        return
    }
    var panel by remember { mutableStateOf(false) }
    var stopSession by remember { mutableStateOf(false) }
    var retake by remember { mutableStateOf(false) }
    var stale by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(view)
    LaunchedEffect(Unit) {
        while (true) {
            stale = SystemClock.elapsedRealtime() - latest.arrived > 1500
            delay(250)
        }
    }
    val c = view.camera
    val authorized = view.report.authorized
    val free = authorized && state.pending == null && !stale
    val action = if (c.stage == Stage.Idle) Action.Start else Action.Stop
    val seconds = model.style.seconds.toString()
    val argument = if (action == Action.Start) seconds else ""
    val now = SystemClock.elapsedRealtime()
    val status = when {
        stale -> stringResource(R.string.lost_camera)
        c.active -> stringResource(c.label(authorized)) + "  " + timer(view.duration(now))
        c.stage == Stage.Countdown -> stringResource(R.string.countdown) + " " + view.left(now)
        else -> stringResource(c.label(authorized))
    }
    Column(Modifier.fillMaxWidth().glass().padding(horizontal = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { panel = true }, modifier = Modifier.weight(1f)) {
                Text("$status ▾", style = MaterialTheme.typography.labelLarge)
            }
            if (authorized && c.active) {
                val pause = if (c.stage == Stage.Paused) Action.Resume else Action.Pause
                TextButton(onClick = { control.submit(pause) }, enabled = free && c.pauseEnabled) {
                    Text(stringResource(if (pause == Action.Resume) R.string.resume_take else R.string.pause_take))
                }
            }
            if (authorized && c.stage == Stage.Idle && c.permits(Action.Retake, seconds)) {
                TextButton(onClick = { retake = true }, enabled = free) { Text(stringResource(R.string.retake)) }
            }
            if (authorized) Button(onClick = { control.submit(action, argument) },
                contentPadding = PaddingValues(horizontal = 12.dp),
                enabled = free && c.permits(action, argument)) {
                Text(stringResource(if (action == Action.Start) R.string.start_video else R.string.stop_video))
            }
        }
        val warning = when {
            state.pending != null -> R.string.sending_command
            state.ack?.answer == Answer.Unknown -> R.string.unknown_command
            state.ack != null && state.ack?.answer != Answer.Accepted -> R.string.rejected_command
            c.pauseFailed -> R.string.pause_failed
            c.thermal >= 3 -> R.string.heat_stop
            c.battery in 0..10 -> R.string.battery_low
            c.standby == Standby.Storage -> R.string.low_stop
            else -> null
        }
        if (warning != null) Text(stringResource(warning), Modifier.padding(horizontal = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelMedium)
    }
    if (panel) CameraPanel(R.string.remote_studio, { panel = false }) {
        Text(status)
        val battery = if (c.battery < 0) "—" else "${c.battery}%"
        val storage = if (c.free < 0) "—" else Formatter.formatShortFileSize(LocalContext.current, c.free)
        val thermal = stringArrayResourceSafe(c.thermal)
        Text(stringResource(R.string.camera_health, battery, storage, thermal))
        if (c.standby != Standby.Closed) {
            Text(stringResource(if (c.front) R.string.front else R.string.rear) + " · " +
                stringResource(if (c.sound) R.string.mic_on else R.string.mic_off))
            c.modes.getOrNull(c.quality)?.let { Text(it) }
        }
        if (authorized) {
            TextButton(onClick = { stopSession = true }, enabled = free) { Text(stringResource(R.string.end_session)) }
            if (c.stage == Stage.Idle) {
                Text(stringResource(R.string.countdown))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in listOf(0, 3, 5, 10)) FilterChip(model.style.seconds == n,
                        { model.configure(model.style.copy(seconds = n)) }, { Text(stringResource(R.string.seconds, n)) })
                }
                if (c.combined && model.loaded) {
                    if (c.script != remember(model.script.content) { scriptMark(model.script.content) }) {
                        Text(stringResource(R.string.different_script))
                    }
                    OutlinedButton(onClick = {
                        control.submit(Action.Style, Snapshot.encodeStyle(model.style))
                        panel = false
                    }, enabled = free && c.standby != Standby.Busy) { Text(stringResource(R.string.apply_style)) }
                }
                Text(stringResource(R.string.video_options), style = MaterialTheme.typography.titleMedium)
                c.modes.forEachIndexed { i, label ->
                    FilterChip(i == c.quality, {
                        control.submit(Action.Quality, i.toString())
                        panel = false
                    }, { Text(label) }, enabled = free && c.standby != Standby.Busy)
                }
            }
        } else Text(stringResource(R.string.approval_needed))
    }
    if (stopSession || retake) {
        val repeat = retake
        fun close() { stopSession = false; retake = false }
        AlertDialog(onDismissRequest = ::close,
            title = { Text(stringResource(if (repeat) R.string.retake else R.string.end_session)) },
            text = { Text(stringResource(if (repeat) R.string.retake_note else R.string.end_note)) },
            confirmButton = { Button(onClick = {
                if (repeat) control.submit(Action.Retake, seconds) else control.submit(Action.End)
                close()
            }, enabled = free && (!repeat || c.permits(Action.Retake, seconds))) {
                Text(stringResource(if (repeat) R.string.retake else R.string.end_session))
            } }, dismissButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun stringArrayResourceSafe(thermal: Int): String =
    androidx.compose.ui.res.stringArrayResource(R.array.thermal_levels).getOrNull(thermal) ?: "—"
