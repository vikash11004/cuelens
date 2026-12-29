package app.cuelens.engine.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.PowerManager
import android.os.SystemClock
import androidx.camera.video.AudioStats
import androidx.camera.video.FileDescriptorOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.video.VideoRecordEvent.Finalize
import app.cuelens.domain.SpaceLevel
import app.cuelens.domain.Stage
import app.cuelens.domain.Take
import app.cuelens.domain.VideoMode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CaptureIssue { Permission, Storage, Space, Heat, Audio, Interrupted, Encoder, Camera, Start, Stop }

data class TakeState(
    val stage: Stage = Stage.Idle,
    val secondsLeft: Int = 0,
    val elapsedSeconds: Long = 0,
    val free: Long? = null,
    val hot: Boolean = false,
    val issue: CaptureIssue? = null,
    val publication: Publication? = null,
    val audio: Boolean = false,
    val slow: Set<VideoMode> = emptySet(),
)

private data class Output(val movie: PendingMovie, val mode: VideoMode, val audio: Boolean)

// Main-thread serialized. The writer keeps only application resources while Finalize is pending.
// The preview lifecycle may end before the muxer and the MediaStore transaction do.
internal class CaptureWriter(private val context: Context, private val store: MovieStore) {
    private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val take = Take()
    private val mutable = MutableStateFlow(TakeState())
    val state = mutable.asStateFlow()
    private var ui: TakeState
        get() = mutable.value
        set(value) { mutable.value = value }
    private var active: Recording? = null
    private var countdown: Job? = null
    private var monitor: Job? = null
    private var retry: Output? = null
    private var closed = false

    fun watch() {
        monitor?.cancel()
        monitor = scope.launch {
            while (isActive) {
                val free = capacity()
                val hot = power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
                ui = ui.copy(free = free, hot = hot)
                val current = selected
                if (current != null && take.stage in listOf(Stage.Starting, Stage.Recording, Stage.Countdown)) {
                    when {
                        hot -> stop(CaptureIssue.Heat)
                        free == null -> stop(CaptureIssue.Storage)
                        current.space(free, ui.audio) == SpaceLevel.Stop -> stop(CaptureIssue.Space)
                    }
                }
                delay(if (take.stage == Stage.Idle) 3000 else 1000)
            }
        }
    }

    private var selected: VideoMode? = null

    fun pause() {
        monitor?.cancel()
        stop(CaptureIssue.Interrupted)
    }

    fun close() {
        closed = true
        pause()
        if (take.stage == Stage.Idle) scope.cancel()
    }

    private suspend fun capacity(): Long? = withContext(Dispatchers.IO) {
        try { store.capacity() } catch (_: RuntimeException) { null }
    }

    fun record(video: VideoCapture<Recorder>, mode: VideoMode, audio: Boolean, seconds: Int) {
        if (closed || retry != null || !take.countdown()) return
        selected = mode
        ui = ui.copy(stage = take.stage, issue = null, publication = null, audio = audio,
            elapsedSeconds = 0, secondsLeft = seconds)
        countdown = scope.launch {
            val deadline = SystemClock.elapsedRealtime() + seconds * 1000L
            while (true) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0) break
                ui = ui.copy(secondsLeft = ((remaining + 999) / 1000).toInt())
                delay(minOf(remaining, 1000L))
            }
            if (!take.start()) return@launch
            ui = ui.copy(stage = take.stage, secondsLeft = 0)
            prepare(video, mode, audio)
        }
    }

    private suspend fun prepare(video: VideoCapture<Recorder>, mode: VideoMode, audio: Boolean) {
        val free = capacity()
        if (take.stage != Stage.Starting) return complete(null, ui.issue)
        if (free == null) return complete(null, CaptureIssue.Storage)
        if (mode.space(free, audio) == SpaceLevel.Stop) return complete(null, CaptureIssue.Space)
        if (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) return complete(null, CaptureIssue.Heat)
        var output: Output? = null
        try {
            val pending = Output(withContext(Dispatchers.IO) { store.create() }, mode, audio)
            output = pending
            if (take.stage != Stage.Starting) return complete(pending, ui.issue)
            val descriptor = withContext(Dispatchers.IO) { pending.movie.open() }
            descriptor.use {
                if (take.stage != Stage.Starting) return complete(pending, ui.issue)
                val options = FileDescriptorOutputOptions.Builder(it)
                    .setFileSizeLimit(free - mode.reserve(audio)).build()
                val request = video.output.prepareRecording(context, options)
                if (audio) {
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PERMISSION_GRANTED) {
                        return complete(pending, CaptureIssue.Permission)
                    }
                    request.withAudioEnabled()
                }
                active = request.start(context.mainExecutor) { event -> onEvent(pending, event) }
            }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            val issue = when (failure) {
                is SecurityException -> CaptureIssue.Permission
                is java.io.IOException -> CaptureIssue.Storage
                else -> CaptureIssue.Start
            }
            if (active == null) complete(output, issue) else stop(issue)
        }
    }

    fun stop(issue: CaptureIssue? = null) {
        if (!take.stop()) return
        ui = ui.copy(stage = take.stage, secondsLeft = 0, issue = issue ?: ui.issue)
        if (take.stage == Stage.Idle) {
            countdown?.cancel()
            selected = null
        } else {
            // If preparation is still doing IO it will observe Finalizing and roll back.
            try {
                active?.stop()
            } catch (_: RuntimeException) {
                ui = ui.copy(issue = CaptureIssue.Stop)
            }
        }
    }

    private fun onEvent(output: Output, event: VideoRecordEvent) {
        if (event is Finalize) {
            active = null
            val issue = when (event.error) {
                Finalize.ERROR_NONE -> ui.issue
                Finalize.ERROR_INSUFFICIENT_STORAGE, Finalize.ERROR_FILE_SIZE_LIMIT_REACHED -> CaptureIssue.Space
                Finalize.ERROR_SOURCE_INACTIVE -> CaptureIssue.Interrupted
                Finalize.ERROR_INVALID_OUTPUT_OPTIONS -> CaptureIssue.Storage
                Finalize.ERROR_ENCODING_FAILED, Finalize.ERROR_RECORDER_ERROR -> CaptureIssue.Encoder
                else -> CaptureIssue.Stop
            }
            complete(output, issue)
            return
        }
        if (event is VideoRecordEvent.Start) take.started()
        val stats = event.recordingStats
        val muted = output.audio && stats.audioStats.audioState in listOf(
            AudioStats.AUDIO_STATE_SOURCE_SILENCED, AudioStats.AUDIO_STATE_SOURCE_ERROR,
            AudioStats.AUDIO_STATE_ENCODER_ERROR, AudioStats.AUDIO_STATE_MUTED,
        )
        ui = ui.copy(stage = take.stage, elapsedSeconds = stats.recordedDurationNanos / 1_000_000_000L,
            issue = if (muted && ui.issue == null) CaptureIssue.Audio else ui.issue)
        if (take.stage == Stage.Recording && output.mode.space(ui.free ?: 0, output.audio) == SpaceLevel.Stop) {
            stop(CaptureIssue.Space)
        }
    }

    fun retryPublication() {
        val output = retry ?: return
        if (!take.retrySave()) return
        complete(output, ui.issue)
    }

    private fun complete(output: Output?, issue: CaptureIssue?) {
        take.stop()
        ui = ui.copy(stage = take.stage, issue = issue, secondsLeft = 0)
        scope.launch {
            val result = withContext(Dispatchers.IO) { output?.movie?.finish(output.mode, output.audio) }
            retry = if (result == Publication.Pending) output else null
            selected = null
            take.finish()
            val slow = if (result == Publication.BelowTarget && output != null)
                ui.slow + output.mode else ui.slow
            ui = ui.copy(stage = take.stage, publication = result, slow = slow)
            if (closed) scope.cancel()
        }
    }
}
