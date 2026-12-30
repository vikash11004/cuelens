package app.cuelens.feature

import android.hardware.display.DisplayManager
import android.text.format.Formatter
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import app.cuelens.Destination
import app.cuelens.Posture
import app.cuelens.PromptModel
import app.cuelens.R
import app.cuelens.core.*
import app.cuelens.domain.Access
import app.cuelens.domain.SpaceLevel
import app.cuelens.domain.Stage
import app.cuelens.engine.camera.*
import kotlinx.coroutines.delay
import java.util.Locale

private enum class Panel { Audio, Quality, Diagnostics, Movie }

@Composable
internal fun CameraScreen(permissions: Permissions, posture: Posture, back: () -> Unit,
    prompts: PromptModel? = null, edit: () -> Unit = {}) {
    val destination = if (prompts == null) Destination.Camera else Destination.Combined
    val camera = permissions.rememberPermission(DevicePermission.Camera)
    val mic = permissions.rememberPermission(DevicePermission.Microphone)
    if (camera.access != Access.Granted) {
        AdaptivePage(posture.hinges, header = { Header(destination, back) }, first = {
            Column(Modifier.fillMaxWidth().glass().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                ModeSymbol(destination.icon, Color(0xFF55AFFF), Color(0xFF303BEB), true)
                Text(stringResource(R.string.camera_intro), style = MaterialTheme.typography.bodyLarge)
                Grant(camera, R.string.grant_camera)
            }
        })
        return
    }
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val status = bars?.isAppearanceLightStatusBars == true
        val navigation = bars?.isAppearanceLightNavigationBars == true
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = status
            bars?.isAppearanceLightNavigationBars = navigation
        }
    }
    val preview = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val engine = remember(owner, preview) { CameraEngine(context.applicationContext, owner, preview) }
    // A configuration change and a DisplayListener update can arrive in either order.
    // Re-read after layout as well, including when a pane moves to another display.
    val host = LocalView.current
    LaunchedEffect(engine, host, LocalConfiguration.current.orientation) {
        withFrameNanos { host.display?.let { engine.rotate(it.rotation) } }
    }
    DisposableEffect(engine) {
        val manager = checkNotNull(context.getSystemService(DisplayManager::class.java))
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (preview.display?.displayId == displayId) {
                    manager.getDisplay(displayId)?.let { engine.rotate(it.rotation) }
                }
            }
        }
        manager.registerDisplayListener(listener, null)
        onDispose {
            manager.unregisterDisplayListener(listener)
            engine.close()
        }
    }
    LifecycleResumeEffect(engine) {
        val orientation = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) = engine.orientation(degrees)
        }
        if (orientation.canDetectOrientation()) orientation.enable()
        host.display?.let { engine.rotate(it.rotation) }
        engine.resume()
        onPauseOrDispose {
            orientation.disable()
            engine.pause()
        }
    }
    val ui by engine.state.collectAsStateWithLifecycle()
    val take by engine.writer.state.collectAsStateWithLifecycle()
    val studio = (LocalActivity.current as app.cuelens.MainActivity).studio
    DisposableEffect(studio, take.stage) {
        studio.localRecording = take.stage == Stage.Recording
        onDispose { studio.localRecording = false }
    }
    val idle = take.stage == Stage.Idle
    var mirror by rememberSaveable { mutableStateOf(true) }
    var cameraSeconds by rememberSaveable { mutableIntStateOf(0) }
    val seconds = prompts?.style?.seconds ?: cameraSeconds
    var audio by rememberSaveable { mutableStateOf(true) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    if (prompts != null) {
        PromptSession(prompts, take.stage, panel == null)
        LaunchedEffect(take.stage, take.sessionId) {
            if (take.stage == Stage.Recording) take.sessionId?.let { prompts.link(it) }
        }
    }
    val ask = mic.access != Access.Granted
    val sound = audio && ui.catalog?.audioAvailable == true
    BindStudioCamera(studio, engine, prompts, sound, !ask, panel != null)
    val switchLabel = stringResource(R.string.switch_lens)
    val optionsLabel = stringResource(R.string.video_options)
    val close: () -> Unit = { panel = null }
    fun shutter() {
        if (!idle) engine.writer.stop()
        else if (sound && ask) panel = Panel.Audio
        else engine.record(sound, seconds)
    }
    BackHandler(enabled = !idle) { engine.writer.stop() }
    LaunchedEffect(ask) {
        if (!ask && panel == Panel.Audio) {
            audio = true
            close()
        }
    }
    CueTheme(isDark = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                val pane = safePanes(constraints.maxWidth, constraints.maxHeight, posture.hinges)
                    .maxBy { it.width().toLong() * it.height() }
                val area = with(LocalDensity.current) {
                    Modifier.absoluteOffset(pane.left.toDp(), pane.top.toDp())
                        .size(pane.width().toDp(), pane.height().toDp())
                }
                Column(area.safeDrawingPadding()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = back, enabled = idle, modifier = Modifier.glass(CircleShape)) {
                            Icon(painterResource(R.drawable.back), stringResource(R.string.back))
                        }
                        val time = take.elapsedSeconds
                        val title = when (take.stage) {
                            Stage.Paused -> stringResource(R.string.take_paused) + String.format(Locale.ROOT,
                                "  %02d:%02d", time / 60, time % 60)
                            Stage.Finalizing -> stringResource(R.string.saving)
                            Stage.Starting -> stringResource(R.string.waiting)
                            Stage.Recording -> String.format(Locale.ROOT, "●  %02d:%02d:%02d",
                                time / 3600, time / 60 % 60, time % 60)
                            else -> stringResource(destination.title)
                        }
                        if (idle && take.movie != null) {
                            TextButton(onClick = { panel = Panel.Movie }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.last_movie))
                            }
                        } else Text(title, Modifier.weight(1f), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (take.stage == Stage.Recording) Color(0xFFFF626C) else Color.White)
                        if (take.stage == Stage.Paused || take.stage == Stage.Recording) {
                            val paused = take.stage == Stage.Paused
                            TextButton(onClick = { engine.writer.changePause(!paused) },
                                enabled = !take.changingPause && (paused || !take.pauseFailed)) {
                                Text(stringResource(if (paused) R.string.resume_prompt else R.string.pause_prompt))
                            }
                        } else IconButton(onClick = { panel = Panel.Diagnostics }, enabled = idle) {
                            Icon(painterResource(R.drawable.info), stringResource(R.string.diagnostics))
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val wide = maxWidth >= 460.dp && maxWidth > maxHeight
                        val rail = if (wide) minOf(264.dp, maxWidth * .45f) else 0.dp
                        val footer = if (wide) 0.dp else minOf(if (prompts == null) 184.dp else 226.dp, maxHeight * 0.52f)
                        Box(Modifier.fillMaxSize().padding(end = rail, bottom = footer).background(Color.Black)) {
                            Viewfinder(engine, preview, ui, take, sound, mirror, prompts)
                        }
                        val controls = if (wide) Modifier.width(rail).fillMaxHeight().align(Alignment.CenterEnd)
                            else Modifier.height(footer).fillMaxWidth().align(Alignment.BottomCenter)
                        Column(controls.padding(4.dp).glass().verticalScroll(rememberScrollState()).padding(horizontal = Space.sm),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                val micLabel = when {
                                    !sound -> R.string.mic_off
                                    ask -> R.string.mic_ask
                                    else -> R.string.mic_on
                                }
                                TextButton(onClick = {
                                    if (ask) panel = Panel.Audio else audio = !audio
                                }, enabled = idle && ui.catalog?.audioAvailable == true, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(micLabel), textAlign = TextAlign.Center)
                                }
                                val level = take.free?.let { ui.mode?.space(it, sound, take.throughput) }
                                val canStart = ui.streaming && ui.mode != null && ui.mode !in ui.rejected &&
                                    level != null && level != SpaceLevel.Stop && !take.hot &&
                                    !take.batteryCritical && !take.preserving && !(sound && take.muted && !ask) &&
                                    take.publication != Publication.Pending
                                Shutter(take.stage, canStart, ::shutter)
                                val lenses = ui.catalog?.lenses.orEmpty()
                                TextButton(onClick = {
                                    val next = (lenses.indexOf(ui.lens) + 1) % lenses.size
                                    engine.select(lenses[next], null)
                                }, enabled = idle && lenses.size > 1,
                                    modifier = Modifier.weight(1f).semantics {
                                        contentDescription = switchLabel
                                    }) {
                                    Text(stringResource(if (ui.lens?.front == true) R.string.front else R.string.rear) +
                                        if (lenses.size > 1) " ↻" else "")
                                }
                            }
                            if (prompts != null) PromptControls(prompts, take.stage, edit = edit)
                            val config = ui.mode?.let { mode ->
                                "${ui.output?.display?.ratio.orEmpty()}  ·  ${mode.summary}"
                            } ?: stringResource(R.string.video_options)
                            TextButton(onClick = { panel = Panel.Quality }, enabled = idle && ui.lens != null,
                                modifier = Modifier.semantics { contentDescription = optionsLabel }) {
                                Text("$config  ·  " + stringResource(R.string.seconds, seconds), textAlign = TextAlign.Center)
                            }
                            val free = take.free?.let { stringResource(R.string.available, Formatter.formatShortFileSize(context, it)) }
                            val estimate = ui.mode?.let { stringResource(R.string.estimate,
                                Formatter.formatShortFileSize(context, it.bytesPerMinute(sound, take.throughput))) }
                            Text(listOfNotNull(estimate, free).joinToString("  ·  "),
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        when (panel) {
            Panel.Audio -> CameraPanel(R.string.mic, close) {
                Text(stringResource(R.string.audio_intro))
                Grant(mic, R.string.grant_audio)
                TextButton(onClick = { audio = false; close() }) { Text(stringResource(R.string.silent)) }
            }
            Panel.Movie -> take.movie?.let { movie ->
                MoviePanel(movie, close, removed = {
                    engine.writer.removeLast(movie)
                    close()
                }, retake = {
                    prompts?.reader?.seek(0.0)
                    close()
                })
            }
            Panel.Quality -> CameraPanel(R.string.video_options, close) {
                ui.output?.display?.let {
                    Text("$it  ·  ${it.ratio}", style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.turn_device), style = MaterialTheme.typography.bodyMedium)
                }
                if (ui.lens?.front == true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.mirror_preview), Modifier.weight(1f))
                        Switch(checked = mirror, onCheckedChange = { mirror = it })
                    }
                    Text(stringResource(R.string.unmirrored), style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
                Options(ui, take.slow, seconds, {
                    if (prompts == null) cameraSeconds = it else prompts.configure(prompts.style.copy(seconds = it))
                }) { mode ->
                    ui.lens?.let { engine.select(it, mode) }
                    close()
                }
            }
            Panel.Diagnostics -> CameraPanel(R.string.diagnostics, close) {
                take.lastFps?.let { Text(stringResource(R.string.measured_fps, it)) }
                Diagnostics(ui)
            }
            null -> Unit
        }
    }
}

@Composable
private fun Shutter(stage: Stage, ready: Boolean, click: () -> Unit) {
    val enabled = when (stage) {
        Stage.Idle -> ready
        Stage.Finalizing -> false
        else -> true
    }
    val label = stringResource(when (stage) {
        Stage.Idle -> R.string.start_video
        Stage.Countdown -> R.string.cancel
        Stage.Finalizing -> R.string.saving
        else -> R.string.stop_video
    })
    val color = if (enabled) Color(0xFFFF3B40) else Color.DarkGray
    Box(Modifier.padding(6.dp).size(68.dp).clip(CircleShape)
        .border(3.dp, if (enabled) Color.White else Color.Gray, CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = click)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        if (stage == Stage.Idle) Box(Modifier.size(54.dp).background(color, CircleShape))
        else Box(Modifier.size(28.dp).background(color, MaterialTheme.shapes.small))
    }
}

@Composable
private fun BoxScope.Viewfinder(engine: CameraEngine, view: PreviewView, ui: CameraUi, take: TakeState, sound: Boolean, mirror: Boolean, prompts: PromptModel?) {
    var point by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(point) { delay(1200); point = null }
    val previewLabel = stringResource(R.string.preview)
    val focusLabel = stringResource(R.string.tap_focus)
    val zoomLabel = stringResource(R.string.zoom)
    val flip = ui.lens?.front == true && !mirror
    val frame = ui.previewFrame?.let { Modifier.aspectRatio(it.aspect) } ?: Modifier.fillMaxSize()
    Box(Modifier.align(Alignment.Center).then(frame).clip(androidx.compose.ui.graphics.RectangleShape)) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize()
            .graphicsLayer { scaleX = if (flip) -1f else 1f }
            .semantics { contentDescription = previewLabel }, update = {
            val scale = if (ui.previewFrame == null) PreviewView.ScaleType.FIT_CENTER else PreviewView.ScaleType.FILL_CENTER
            if (it.scaleType != scale) it.scaleType = scale
            it.keepScreenOn = take.stage != Stage.Idle
        })
        if (ui.lens?.canFocus == true && ui.streaming) {
            Box(Modifier.fillMaxSize().pointerInput(engine, flip) {
                detectTapGestures { tap ->
                    point = tap
                    engine.focus(if (flip) view.width - tap.x else tap.x, tap.y)
                }
            }.semantics {
                onClick(focusLabel) {
                    engine.focus(view.width / 2f, view.height / 2f)
                    true
                }
            })
            point?.let { p ->
                Box(Modifier.offset { IntOffset(p.x.toInt() - 22.dp.roundToPx(), p.y.toInt() - 22.dp.roundToPx()) }
                    .size(44.dp).border(2.dp, Color.White, CircleShape))
            }
        }
    }
    if (ui.streaming && ui.maxZoom > ui.minZoom) {
        Row(Modifier.align(Alignment.BottomCenter).padding(Space.sm).widthIn(max = 260.dp)
            .background(Color.Black.copy(alpha = .65f), CircleShape).padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically) {
            Text(String.format(Locale.ROOT, "%.1f×", ui.zoom))
            val slider = remember(ui.minZoom, ui.maxZoom) {
                SliderState(ui.zoom, trackRange = ui.minZoom..ui.maxZoom)
            }
            LaunchedEffect(ui.zoom) { slider.value = ui.zoom }
            Slider(slider, engine::zoom, Modifier.weight(1f).padding(start = Space.sm).semantics {
                contentDescription = zoomLabel
            })
        }
    }
    if (prompts != null) {
        FloatingPrompt(prompts)
        Countdown(prompts.reader.countdown, Modifier.align(Alignment.Center))
    }
    if (take.stage == Stage.Finalizing) LinearProgressIndicator(Modifier.align(Alignment.Center))
    if (take.stage == Stage.Countdown && take.secondsLeft > 0) {
        Text(take.secondsLeft.toString(), Modifier.align(Alignment.Center)
            .background(Color.Black.copy(alpha = .65f), CircleShape).padding(Space.lg),
            style = MaterialTheme.typography.headlineLarge)
    } else if (!ui.streaming && ui.issue == null) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
    val audio = if (take.stage == Stage.Idle) sound else take.audio
    val level = take.free?.let { ui.mode?.space(it, audio, take.throughput) }
    val warning = when {
        take.hot -> R.string.heat_stop
        take.batteryCritical -> R.string.battery_stop
        level == SpaceLevel.Stop -> R.string.low_stop
        level == SpaceLevel.Warn -> R.string.low_warning
        take.free == null && ui.streaming -> R.string.read_space
        take.batteryLow -> R.string.battery_low
        else -> null
    }
    val notices = listOfNotNull(warning, ui.issue?.message, take.issue?.message,
        R.string.pause_failed.takeIf { take.pauseFailed },
        R.string.audio_muted.takeIf { audio && take.muted },
        R.string.audio_quiet.takeIf { take.quiet && !take.muted },
        R.string.track_timing.takeIf { take.timingWarning },
        take.publication?.message,
        R.string.orientation_warning.takeIf { take.movie?.orientationWarning == true && take.stage == Stage.Idle },
        R.string.history_failed.takeIf { take.historyFailed },
        R.string.preview_crop.takeIf { ui.framingDiffers },
        R.string.rotate_capture.takeIf { ui.rotationDiffers && take.stage == Stage.Idle },
        R.string.software.takeIf { ui.mode?.hardware == false }).distinct()
    val recovery = take.stage == Stage.Idle && (take.recoveryFailed || take.incomplete > 0 ||
        take.recovered > 0 || take.preserved || take.preserving)
    if (notices.isNotEmpty() || recovery) {
        Column(Modifier.align(if (prompts == null) Alignment.TopCenter else Alignment.BottomCenter)
            .padding(bottom = if (prompts != null && ui.maxZoom > ui.minZoom) 60.dp else 0.dp).padding(Space.sm).widthIn(max = 440.dp)
            .heightIn(max = 144.dp).background(Color.Black.copy(alpha = .78f), MaterialTheme.shapes.medium)
            .verticalScroll(rememberScrollState()).padding(horizontal = Space.md, vertical = Space.sm)
            .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally) {
            for (notice in notices) Text(stringResource(notice), style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center)
            if (recovery) {
                if (take.recovered > 0) Text(stringResource(R.string.recovered_movies, take.recovered))
                if (take.recoveryFailed) Text(stringResource(R.string.recovery_failed))
                if (take.preserved) Text(stringResource(R.string.preserved))
                if (take.incomplete > 0) {
                    Text(stringResource(R.string.recovery_available, take.incomplete))
                    TextButton(onClick = engine.writer::preserve, enabled = !take.preserving) {
                        Text(stringResource(if (take.preserving) R.string.saving else R.string.preserve_bytes))
                    }
                }
            }
            if (take.stage == Stage.Idle && (take.publication == Publication.Pending || take.recoveryFailed)) {
                TextButton(onClick = engine.writer::retryPublication) { Text(stringResource(R.string.retry)) }
            } else if (take.stage == Stage.Idle && (ui.issue in listOf(CameraIssue.Busy, CameraIssue.Hardware,
                    CameraIssue.Configuration, CameraIssue.Disabled, CameraIssue.Inspection, CameraIssue.NoLens) ||
                    take.issue == CaptureIssue.Encoder || take.free == null)) {
                TextButton(onClick = engine::scan) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}
