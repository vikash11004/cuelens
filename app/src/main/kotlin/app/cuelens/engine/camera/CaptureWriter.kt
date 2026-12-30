package app.cuelens.engine.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.media.AudioManager
import android.os.BatteryManager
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
import app.cuelens.domain.CaptureHealth
import app.cuelens.data.CaptureHistory
import app.cuelens.data.settingsStore
import app.cuelens.domain.Framing
import app.cuelens.domain.Stage
import app.cuelens.domain.Take
import app.cuelens.domain.VideoMode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CaptureIssue { Permission, Storage, Space, Heat, Battery, Audio, Interrupted, Encoder, Camera, Start, Stop }

data class TakeState(
    val sessionId: String? = null,
    val stage: Stage = Stage.Idle,
    val secondsLeft: Int = 0,
    val elapsedSeconds: Long = 0,
    val elapsedMs: Long = 0,
    val sampleMs: Long = 0,
    val deadlineMs: Long = 0,
    val number: Long = 0,
    val changingPause: Boolean = false,
    val pauseFailed: Boolean = false,
    val batteryPercent: Int = -1,
    val thermal: Int = -1,
    val free: Long? = null,
    val hot: Boolean = false,
    val issue: CaptureIssue? = null,
    val movie: Movie? = null,
    val publication: Publication? = null,
    val audio: Boolean = false,
    val slow: Set<VideoMode> = emptySet(),
    val lastFps: Double? = null,
    val timingWarning: Boolean = false,
    val quiet: Boolean = false,
    val muted: Boolean = false,
    val historyFailed: Boolean = false,
    val throughput: Long = 0,
    val batteryLow: Boolean = false,
    val batteryCritical: Boolean = false,
    val recovered: Int = 0,
    val incomplete: Int = 0,
    val recoveryFailed: Boolean = false,
    val preserving: Boolean = false,
    val preserved: Boolean = false,
)

private data class Output(val movie: PendingMovie, val mode: VideoMode, val audio: Boolean, val expected: Framing)

// Main-thread serialized. The writer keeps only application resources while Finalize is pending.
// The preview lifecycle may end before the muxer and the MediaStore transaction do.
internal class CaptureWriter(
    private val context: Context,
    private val store: MovieStore,
    private val history: CaptureHistory = CaptureHistory(context.settingsStore),
) {
    private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val battery = context.getSystemService(BatteryManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val take = Take()
    private val mutable = MutableStateFlow(TakeState())
    val state = mutable.asStateFlow()
    private var ui: TakeState
        get() = mutable.value
        set(value) { mutable.value = value }
    private var active: Recording? = null

    fun removeLast(movie: Movie) {
        if (ui.stage == Stage.Idle && ui.movie == movie) ui = ui.copy(movie = null, publication = null)
    }
    private var countdown: Job? = null
    private var monitor: Job? = null
    private var recovery: Job? = null
    private var damaged = listOf<android.net.Uri>()
    private var health = CaptureHealth()
    private var closed = false

    suspend fun loadHistory(modes: List<VideoMode>) {
        try {
            val previous = history.slow(modes)
            ui = ui.copy(slow = if (ui.historyFailed) previous + ui.slow else previous, historyFailed = false)
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            ui = ui.copy(historyFailed = true)
        }
    }

    fun retryPublication() {
        if (closed || recovery?.isActive == true || ui.preserving || take.stage != Stage.Idle) return
        recovery = scope.launch {
            val result = withContext(Dispatchers.IO) { store.recover(context.packageName) }
            damaged = (damaged + result.incomplete).distinct()
            if (take.stage == Stage.Idle && !result.failed) damaged = result.incomplete
            ui = ui.copy(movie = if (ui.publication == Publication.Pending || ui.movie == null)
                result.latest ?: ui.movie else ui.movie,
                recovered = result.saved, incomplete = damaged.size, recoveryFailed = result.failed,
                publication = if (ui.publication == Publication.Pending && !result.failed) null else ui.publication)
        }
    }

    fun preserve() {
        if (closed || take.stage != Stage.Idle || recovery?.isActive == true || ui.preserving) return
        val source = damaged.firstOrNull() ?: return
        ui = ui.copy(preserving = true, preserved = false)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.preserve(source) }
                damaged = damaged.drop(1)
                ui = ui.copy(incomplete = damaged.size, preserved = true, recoveryFailed = false)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                ui = ui.copy(recoveryFailed = true)
            } finally {
                ui = ui.copy(preserving = false)
            }
        }
    }

    private fun batteryLevel(): Int {
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: return -1
        return if (battery.isCharging) -1 else level
    }

    fun watch() {
        if (recovery == null) retryPublication()
        monitor?.cancel()
        monitor = scope.launch {
            while (isActive) {
                val free = capacity()
                val thermal = power.currentThermalStatus
                val hot = thermal >= PowerManager.THERMAL_STATUS_SEVERE
                val percent = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    ?.takeIf { it in 0..100 } ?: -1
                val level = batteryLevel()
                ui = ui.copy(free = free, hot = hot, muted = audioManager?.isMicrophoneMute == true,
                    batteryPercent = percent, thermal = thermal,
                    batteryLow = level in 0..10, batteryCritical = level in 0..2)
                val current = selected
                if (current != null && take.stage in listOf(Stage.Starting, Stage.Recording, Stage.Paused, Stage.Countdown)) {
                    when {
                        hot -> stop(CaptureIssue.Heat)
                        ui.batteryCritical -> stop(CaptureIssue.Battery)
                        free == null -> stop(CaptureIssue.Storage)
                        current.space(free, ui.audio, ui.throughput) == SpaceLevel.Stop -> stop(CaptureIssue.Space)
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

    fun record(video: VideoCapture<Recorder>, mode: VideoMode, audio: Boolean, seconds: Int, expected: Framing,
        allowed: () -> Boolean = { true }) {
        if (closed || ui.preserving || ui.publication == Publication.Pending || !take.countdown()) return
        selected = mode
        health = CaptureHealth()
        val deadline = SystemClock.elapsedRealtime() + seconds * 1000L
        ui = ui.copy(stage = take.stage, sessionId = null, issue = null, publication = null, audio = audio,
            deadlineMs = deadline, number = ui.number + 1, elapsedMs = 0, sampleMs = 0, changingPause = false,
            pauseFailed = false,
            elapsedSeconds = 0, secondsLeft = seconds, timingWarning = false, quiet = false,
            throughput = 0, lastFps = null, recovered = 0, preserved = false)
        countdown = scope.launch {
            while (true) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0) break
                ui = ui.copy(secondsLeft = ((remaining + 999) / 1000).toInt())
                delay(minOf(remaining, 1000L))
            }
            if (!allowed()) return@launch stop(CaptureIssue.Interrupted)
            if (!take.start()) return@launch
            ui = ui.copy(stage = take.stage, secondsLeft = 0)
            prepare(video, mode, audio, expected, allowed)
        }
    }

    private suspend fun prepare(video: VideoCapture<Recorder>, mode: VideoMode, audio: Boolean, expected: Framing,
        allowed: () -> Boolean) {
        val free = capacity()
        if (take.stage != Stage.Starting) return complete(null, ui.issue)
        if (free == null) return complete(null, CaptureIssue.Storage)
        if (mode.space(free, audio) == SpaceLevel.Stop) return complete(null, CaptureIssue.Space)
        if (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) return complete(null, CaptureIssue.Heat)
        if (batteryLevel() in 0..2) return complete(null, CaptureIssue.Battery)
        if (audio && audioManager?.isMicrophoneMute == true) return complete(null, CaptureIssue.Audio)
        var output: Output? = null
        try {
            val pending = Output(withContext(Dispatchers.IO) { store.create() }, mode, audio, expected)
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
                // Authorization is checked up to the shutter. Once started the recording is autonomous.
                if (!allowed()) return complete(pending, CaptureIssue.Interrupted)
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

    private var pauseTimeout: Job? = null

    fun changePause(pause: Boolean): Boolean {
        val recording = active ?: return false
        if (ui.changingPause || take.stage != (if (pause) Stage.Recording else Stage.Paused)) return false
        return try {
            if (pause) recording.pause() else recording.resume()
            ui = ui.copy(changingPause = true)
            pauseTimeout = scope.launch {
                delay(3000)
                ui = ui.copy(changingPause = false, pauseFailed = true)
            }
            true
        } catch (_: RuntimeException) {
            ui = ui.copy(pauseFailed = true)
            false
        }
    }

    fun stop(issue: CaptureIssue? = null) {
        if (!take.stop()) return
        pauseTimeout?.cancel()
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
            pauseTimeout?.cancel()
            ui = ui.copy(elapsedMs = event.recordingStats.recordedDurationNanos / 1_000_000L, changingPause = false)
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
        if (event is VideoRecordEvent.Pause || event is VideoRecordEvent.Resume) {
            if (event is VideoRecordEvent.Pause) take.paused() else take.resumed()
            pauseTimeout?.cancel()
            ui = ui.copy(changingPause = false, pauseFailed = false)
        }
        val stats = event.recordingStats
        health.update(stats.recordedDurationNanos, stats.numBytesRecorded,
            if (output.audio) stats.audioStats.audioAmplitude else null)
        val muted = output.audio && stats.audioStats.audioState in listOf(
            AudioStats.AUDIO_STATE_SOURCE_SILENCED, AudioStats.AUDIO_STATE_SOURCE_ERROR,
            AudioStats.AUDIO_STATE_ENCODER_ERROR, AudioStats.AUDIO_STATE_MUTED,
        )
        ui = ui.copy(stage = take.stage, sessionId = output.movie.uri.toString(),
            elapsedMs = stats.recordedDurationNanos / 1_000_000L, sampleMs = SystemClock.elapsedRealtime(),
            elapsedSeconds = stats.recordedDurationNanos / 1_000_000_000L,
            quiet = health.quiet, throughput = health.bytesPerMinute,
            issue = if (muted && ui.issue == null) CaptureIssue.Audio else ui.issue)
        if (take.stage == Stage.Recording && output.mode.space(ui.free ?: 0, output.audio, ui.throughput) == SpaceLevel.Stop) {
            stop(CaptureIssue.Space)
        }
    }

    private fun complete(output: Output?, issue: CaptureIssue?) {
        take.stop()
        ui = ui.copy(stage = take.stage, issue = issue, secondsLeft = 0)
        scope.launch {
            val result = withContext(Dispatchers.IO) { output?.movie?.finish(output.mode, output.audio, output.expected) }
            val sample = output?.movie?.sample
            if (result == Publication.Unverified && output != null) damaged = (damaged + output.movie.uri).distinct()
            var slow = ui.slow
            if (output != null && sample != null && sample.reliable() && result != Publication.UnexpectedFormat) {
                val missed = output.mode.missedTarget(sample.frames, sample.durationUs)
                slow = if (missed) slow + output.mode else slow - output.mode
                try {
                    history.record(output.mode, missed)
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    ui = ui.copy(historyFailed = true)
                }
            }
            selected = null
            take.finish()
            val published = output?.movie?.movie?.takeUnless { result == Publication.Pending }
            ui = ui.copy(movie = published ?: ui.movie, stage = take.stage, publication = result, slow = slow, throughput = 0,
                lastFps = sample?.fps, timingWarning = output?.movie?.timingWarning == true,
                incomplete = damaged.size)
            if (closed) scope.cancel()
        }
    }
}
