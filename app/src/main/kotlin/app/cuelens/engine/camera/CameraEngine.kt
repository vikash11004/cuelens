package app.cuelens.engine.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.camera.camera2.interop.cameraId
import androidx.camera.core.Camera
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import app.cuelens.domain.Stage
import app.cuelens.domain.VideoMode
import app.cuelens.domain.VideoPolicy
import app.cuelens.domain.cameraRotation
import app.cuelens.domain.fitsPreview
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

enum class CameraIssue { NoLens, Inspection, Configuration, Hardware, Busy, Disabled, Focus, Zoom, Fallback, NoAuto }

data class CameraUi(
    val catalog: Catalog? = null,
    val lens: Lens? = null,
    val mode: VideoMode? = null,
    val automatic: Boolean = true,
    val streaming: Boolean = false,
    val issue: CameraIssue? = null,
    val zoom: Float = 1f,
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val rejected: Set<VideoMode> = emptySet(),
    val framingDiffers: Boolean = false,
    val rotationDiffers: Boolean = false,
)

// Only the camera destination owns these use cases. Never unbind unrelated clients.
internal class CameraEngine(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val view: PreviewView,
    val writer: CaptureWriter = CaptureWriter(context, MovieStore(context.contentResolver)),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(CameraUi())
    val state = mutable.asStateFlow()
    private var ui: CameraUi
        get() = mutable.value
        set(value) { mutable.value = value }
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var session: SessionConfig? = null
    private var streams: Streams? = null
    private var load: Job? = null
    private var timeout: Job? = null
    private var resumed = false
    private var rotation = 0
    private var physicalRotation: Int? = null
    private var preview: Preview? = null

    init {
        scope.launch {
            writer.state.collect { take ->
                if (take.stage == Stage.Idle && ui.mode in take.slow && ui.automatic) {
                    // Preserve the visible selection. Never silently switch format between takes.
                    ui = ui.copy(automatic = false)
                }
            }
        }
    }

    private val streamObserver = Observer<PreviewView.StreamState> {
        val streaming = it == PreviewView.StreamState.STREAMING
        if (streaming) timeout?.cancel()
        ui = ui.copy(streaming = streaming)
    }
    private val zoomObserver = Observer<ZoomState> {
        ui = ui.copy(zoom = it.zoomRatio, minZoom = it.minZoomRatio, maxZoom = it.maxZoomRatio)
    }
    private val cameraObserver = Observer<CameraState> { state ->
        val error = state.error ?: return@Observer
        val issue = when (error.code) {
            CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> CameraIssue.Busy
            CameraState.ERROR_CAMERA_DISABLED -> CameraIssue.Disabled
            CameraState.ERROR_STREAM_CONFIG -> CameraIssue.Configuration
            else -> CameraIssue.Hardware
        }
        val mode = ui.mode
        if (issue == CameraIssue.Configuration && mode != null) ui = ui.copy(rejected = ui.rejected + mode)
        ui = ui.copy(issue = issue, streaming = false)
        writer.stop(CaptureIssue.Camera)
    }

    fun resume() {
        resumed = true
        writer.watch()
        view.previewStreamState.observe(owner, streamObserver)
        val lens = ui.lens
        if (lens == null) scan() else bind(lens, ui.mode.takeUnless { ui.automatic })
    }

    fun scan() {
        if (!resumed || writer.state.value.stage != Stage.Idle) return
        load?.cancel()
        unbind()
        val previous = ui.lens?.id
        ui = CameraUi()
        load = scope.launch {
            try {
                val service = ProcessCameraProvider.awaitInstance(context)
                provider = service
                val infos = service.availableCameraInfos
                val catalog = withContext(Dispatchers.IO) {
                    CameraCatalog().inspect(infos,
                        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE))
                }
                writer.loadHistory(catalog.lenses.flatMap { it.modes })
                ui = ui.copy(catalog = catalog)
                val lens = catalog.lenses.firstOrNull { it.id == previous } ?: catalog.lenses.firstOrNull()
                if (lens == null) ui = ui.copy(issue = CameraIssue.NoLens)
                else bind(lens, null)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                ui = ui.copy(issue = CameraIssue.Inspection)
            }
        }
    }

    fun select(lens: Lens, mode: VideoMode?) {
        if (!resumed || writer.state.value.stage != Stage.Idle || lens !in ui.catalog?.lenses.orEmpty()) return
        if (mode != null && (mode !in lens.modes || mode in ui.rejected)) return
        bind(lens, mode)
    }

    private fun bind(lens: Lens, requested: VideoMode?) {
        val service = provider ?: return
        unbind()
        ui = CameraUi(ui.catalog, lens, automatic = requested == null, rejected = ui.rejected)
        val info = service.availableCameraInfos.firstOrNull { it.cameraId == lens.id }
        if (info == null) {
            ui = ui.copy(issue = CameraIssue.NoLens)
            return
        }
        val candidates = if (requested == null) VideoPolicy.automatic(lens.modes - writer.state.value.slow)
            else listOf(requested)
        for (mode in candidates) {
            if (mode in ui.rejected) continue
            try {
                val pair = Streams(mode)
                pair.preview.targetRotation = rotation
                pair.video.targetRotation = rotation
                val config = pair.session(mode.rate)
                require(info.isSessionConfigSupported(config))
                pair.preview.setSurfaceProvider(view.surfaceProvider)
                session = config
                val bound = service.bindToLifecycle(owner, info.cameraSelector, config)
                val size = checkNotNull(pair.video.resolutionInfo).resolution
                require(maxOf(size.width, size.height) == mode.width && minOf(size.width, size.height) == mode.height)
                streams = pair
                preview = pair.preview
                val previewSize = pair.preview.resolutionInfo?.cropRect
                val ratio = previewSize?.let { maxOf(it.width(), it.height()).toFloat() / minOf(it.width(), it.height()) }
                ui = ui.copy(mode = mode,
                    framingDiffers = ratio == null || kotlin.math.abs(ratio - mode.width.toFloat() / mode.height) > 0.015f,
                    rotationDiffers = (physicalRotation ?: rotation) != rotation,
                    issue = if (requested == null && mode != candidates.first()) CameraIssue.Fallback else null)
                observe(bound)
                return
            } catch (_: RuntimeException) {
                unbind()
                ui = ui.copy(rejected = ui.rejected + mode, issue = CameraIssue.Configuration)
            }
        }
        // Keep a real preview on cameras with no validated recording session.
        try {
            val preview = Preview.Builder().setTargetRotation(rotation).build()
            preview.setSurfaceProvider(view.surfaceProvider)
            val config = SessionConfig(preview)
            session = config
            this.preview = preview
            ui = ui.copy(issue = if (candidates.isEmpty() && lens.modes.any { it !in ui.rejected })
                CameraIssue.NoAuto else CameraIssue.Configuration)
            observe(service.bindToLifecycle(owner, info.cameraSelector, config))
        } catch (_: RuntimeException) {
            unbind()
            ui = ui.copy(issue = CameraIssue.Hardware)
        }
    }

    private fun observe(bound: Camera) {
        camera = bound
        bound.cameraInfo.cameraState.observe(owner, cameraObserver)
        bound.cameraInfo.zoomState.observe(owner, zoomObserver)
        timeout = scope.launch {
            delay(12_000)
            if (!ui.streaming && ui.issue == null) ui = ui.copy(issue = CameraIssue.Hardware)
        }
    }

    fun rotate(value: Int) {
        rotation = value
        preview?.targetRotation = value
        updateVideoRotation()
    }

    fun orientation(degrees: Int) {
        physicalRotation = cameraRotation(degrees, physicalRotation)
        updateVideoRotation()
    }

    private fun updateVideoRotation() {
        if (writer.state.value.stage != Stage.Idle) return
        val target = physicalRotation ?: rotation
        val video = streams?.video ?: return
        if (video.targetRotation != target) video.targetRotation = target
        if (ui.rotationDiffers != (target != rotation)) ui = ui.copy(rotationDiffers = target != rotation)
    }

    fun record(audio: Boolean, seconds: Int) {
        val video = streams?.video ?: return
        val mode = ui.mode ?: return
        if (!resumed || !ui.streaming || mode in ui.rejected || writer.state.value.stage != Stage.Idle) return
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ui = ui.copy(issue = CameraIssue.Disabled)
            return
        }
        updateVideoRotation()
        writer.record(video, mode, audio, seconds)
    }

    fun focus(x: Float, y: Float) {
        val current = camera ?: return
        if (!ui.streaming || ui.lens?.canFocus != true) return
        val info = preview?.resolutionInfo ?: return
        val rect = info.cropRect
        val aspect = if (info.rotationDegrees % 180 == 0) rect.width().toFloat() / rect.height()
            else rect.height().toFloat() / rect.width()
        if (!fitsPreview(x, y, view.width, view.height, aspect)) return
        val serial = ++focusRequest
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
            .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        if (!current.cameraInfo.isFocusMeteringSupported(action)) {
            ui = ui.copy(issue = CameraIssue.Focus)
            return
        }
        val result = current.cameraControl.startFocusAndMetering(action)
        result.addListener({
            if (serial == focusRequest && current == camera && !result.isCancelled) {
                try {
                    if (!result.get().isFocusSuccessful) {
                        val reset = current.cameraControl.cancelFocusAndMetering()
                        reset.addListener({
                            if (serial == focusRequest && current == camera) {
                                try { reset.get() } catch (_: Exception) { ui = ui.copy(issue = CameraIssue.Focus) }
                            }
                        }, context.mainExecutor)
                        ui = ui.copy(issue = CameraIssue.Focus)
                    }
                    else if (ui.issue == CameraIssue.Focus) ui = ui.copy(issue = null)
                } catch (_: Exception) {
                    ui = ui.copy(issue = CameraIssue.Focus)
                }
            }
        }, context.mainExecutor)
    }

    private var focusRequest = 0L
    private var zoomRequest = 0L

    fun zoom(value: Float) {
        val current = camera ?: return
        val serial = ++zoomRequest
        val result = current.cameraControl.setZoomRatio(value.coerceIn(ui.minZoom, ui.maxZoom))
        result.addListener({
            if (serial == zoomRequest && current == camera) {
                try {
                    result.get()
                    if (ui.issue == CameraIssue.Zoom) ui = ui.copy(issue = null)
                } catch (_: Exception) {
                    ui = ui.copy(issue = CameraIssue.Zoom)
                }
            }
        }, context.mainExecutor)
    }

    private fun unbind() {
        timeout?.cancel()
        camera?.cameraInfo?.cameraState?.removeObserver(cameraObserver)
        camera?.cameraInfo?.zoomState?.removeObserver(zoomObserver)
        camera = null
        streams = null
        preview = null
        try {
            session?.let { provider?.unbind(it) }
        } catch (_: RuntimeException) {
            ui = ui.copy(issue = CameraIssue.Hardware)
        }
        session = null
        ui = ui.copy(streaming = false)
    }

    fun pause() {
        resumed = false
        physicalRotation = null
        writer.pause()
        load?.cancel()
        view.previewStreamState.removeObserver(streamObserver)
        unbind()
    }

    fun close() {
        pause()
        writer.close()
        scope.cancel()
    }
}
