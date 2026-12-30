package app.cuelens.domain

import java.util.UUID

enum class Action { Start, Stop, Pause, Resume, Retake, Quality, Style, End }
enum class Answer { Accepted, Locked, Stale, Duplicate, Unavailable, Unknown }
enum class Standby { Closed, Preparing, Microphone, Storage, Hot, Battery, Busy, Ready }
enum class Outcome { None, Saved, Check, Failed }

data class CameraReport(
    val stage: Stage = Stage.Idle,
    val standby: Standby = Standby.Closed,
    val take: Long = 0,
    val deadline: Long = 0,
    val elapsed: Long = 0,
    val battery: Int = -1,
    val free: Long = -1,
    val thermal: Int = -1,
    val pauseEnabled: Boolean = false,
    val pauseFailed: Boolean = false,
    val sound: Boolean = false,
    val outcome: Outcome = Outcome.None,
    val quality: Int = -1,
    val modes: List<String> = emptyList(),
    val combined: Boolean = false,
    val word: Double = 0.0,
    val speed: Int = 0,
    val scrolling: Boolean = false,
    val script: String = "",
    val front: Boolean = false
) {
    val active get() = stage == Stage.Recording || stage == Stage.Paused

    fun permits(action: Action, argument: String): Boolean = when (action) {
        Action.Start, Action.Retake -> stage == Stage.Idle && standby == Standby.Ready &&
            argument in listOf("0", "3", "5", "10") &&
            (action != Action.Retake || outcome in listOf(Outcome.Saved, Outcome.Check))
        Action.Stop -> stage != Stage.Idle && stage != Stage.Finalizing && argument.isEmpty()
        Action.Pause -> pauseEnabled && stage == Stage.Recording && argument.isEmpty()
        Action.Resume -> pauseEnabled && stage == Stage.Paused && argument.isEmpty()
        Action.Quality -> stage == Stage.Idle && standby != Standby.Busy &&
            argument.toIntOrNull() in modes.indices && modes[argument.toInt()].isNotEmpty()
        Action.Style -> combined && stage == Stage.Idle && standby != Standby.Busy && argument.isNotEmpty()
        Action.End -> argument.isEmpty()
    }

    // Only changes that could alter a command's meaning invalidate its preconditions.
    fun controls() = copy(elapsed = 0, battery = -1, free = -1, thermal = -1, word = 0.0, scrolling = false)
}

data class Order(val channel: String, val serial: Long, val revision: Long, val observed: Long,
    val action: Action, val argument: String = "") {
    val id get() = "$channel.$serial"
}

data class Ack(val id: String, val answer: Answer)

data class Report(val channel: String, val revision: Long, val authorized: Boolean,
    val received: Long, val sent: Long, val camera: CameraReport) {
    fun order(serial: Long, action: Action, argument: String = "") =
        Order(channel, serial, revision, sent, action, argument)
}

// Confined to the camera main thread. Every authenticated socket starts a fresh command space.
class Director(val channel: String = UUID.randomUUID().toString()) {
    private var highest = 0L
    private var revision = 0L
    private var previous: CameraReport? = null
    private var grant = 0L
    private var lastSent = -1L
    private var last: Ack? = null

    private fun observe(camera: CameraReport, authority: Long) {
        val controls = camera.controls()
        if (previous != controls || grant != authority) {
            previous = controls
            grant = authority
            revision++
        }
    }

    fun report(camera: CameraReport, authority: Long, received: Long, sent: Long): Report {
        observe(camera, authority)
        lastSent = sent
        return Report(channel, revision, grant != 0L, received, sent, camera)
    }

    fun handle(command: Order, camera: CameraReport, authority: Long, now: Long,
        apply: (Order) -> Boolean): Ack {
        observe(camera, authority)
        if (command.channel != channel) return Ack(command.id, Answer.Stale)
        last?.let { if (it.id == command.id) return it }
        if (command.serial <= highest) return Ack(command.id, Answer.Duplicate)
        highest = command.serial
        val answer = when {
            authority == 0L -> Answer.Locked
            command.revision != revision || lastSent < 0 || command.observed != lastSent ||
                now - lastSent !in 0..1500 -> Answer.Stale
            !camera.permits(command.action, command.argument) -> Answer.Unavailable
            apply(command) -> Answer.Accepted
            else -> Answer.Unavailable
        }
        return Ack(command.id, answer).also { last = it }
    }
}

// Estimate camera elapsedRealtime minus reader elapsedRealtime. Exclude processing time and
// prefer the least congested round trip in a rolling window. Recreate for every socket.
class StudioClock {
    private val samples = ArrayDeque<Pair<Long, Long>>()
    fun sample(start: Long, received: Long, sent: Long, finish: Long): Long {
        require(start <= finish && received in 0..sent && sent < Long.MAX_VALUE / 4)
        val delay = ((finish - start) - (sent - received)).coerceAtLeast(0)
        val offset = ((received - start) + (sent - finish)) / 2
        if (samples.size >= 20) samples.removeFirst()
        samples.addLast(delay to offset)
        return samples.minBy { it.first }.second
    }
}

data class RemoteView(val report: Report, val offset: Long, val arrived: Long) {
    val camera get() = report.camera
    fun left(now: Long) = if (camera.stage != Stage.Countdown) 0 else
        ((camera.deadline - (now + offset) + 999) / 1000L).coerceIn(0, 10).toInt()
    fun age(now: Long) = (now + offset - report.sent).coerceIn(0, 1500)
    fun duration(now: Long) = camera.elapsed + if (camera.stage == Stage.Recording) age(now) else 0
    fun position(now: Long, wpm: Int): Double = if (camera.combined && camera.script.isNotEmpty())
        camera.word + if (camera.scrolling) age(now) * camera.speed / 60000.0 else 0.0
    else duration(now) * wpm / 60000.0
}
