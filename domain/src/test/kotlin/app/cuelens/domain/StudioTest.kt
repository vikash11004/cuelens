package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class StudioTest {
    private val ready = CameraReport(standby = Standby.Ready, battery = 72, free = 5000000,
        thermal = 2, quality = 0, modes = listOf("720p", "1080p"))
    private val director = Director()
    private val reader = UUID.randomUUID().toString()

    @Test fun onlyConfirmedEventsEnterRecordingAndPaused() {
        val take = Take()
        assertFalse(take.paused())
        assertTrue(take.countdown())
        assertTrue(take.start())
        assertEquals(Stage.Starting, take.stage)
        assertFalse(take.resumed())
        assertTrue(take.started())
        assertTrue(take.paused())
        assertFalse(take.paused())
        assertTrue(take.resumed())
        assertTrue(take.paused())
        assertTrue(take.stop())
        assertFalse(take.resumed())
        assertFalse(take.countdown())
        assertTrue(take.finish())
        assertTrue(take.countdown())
    }

    @Test fun requiresFreshExplicitAuthorizationAndMatchingCameraState() {
        val report = director.report(ready, 1, 200, 215)
        var calls = 0
        fun send(i: Long, grant: Long, state: CameraReport, now: Long = 230) =
            director.handle(report.order(i, Action.Start, "3"), state, grant, now) { calls++; true }.answer
        assertEquals(Answer.Locked, send(1, 0, ready))
        assertEquals(Answer.Stale, send(2, 2, ready))
        assertEquals(Answer.Stale, send(3, 2, ready.copy(quality = 1)))
        assertEquals(0, calls)
        val updated = director.report(ready, 2, 250, 255)
        assertEquals(Answer.Stale, director.handle(updated.order(4, Action.Start, "3"), ready, 2, 1756) {
            fail(); true
        }.answer)
    }

    @Test fun duplicateLostAckAndReconnectNeverRepeatAction() {
        val first = director.report(ready, 1, 10, 11)
        val start = first.order(1, Action.Start, "0")
        var calls = 0
        fun send(d: Director, cmd: Order) = d.handle(cmd, ready, 1, 11) { calls++; true }
        assertEquals(Answer.Accepted, send(director, start).answer)
        assertEquals(Ack(start.id, Answer.Accepted), send(director, start))
        assertEquals(Answer.Unavailable, send(director, first.order(2, Action.Stop)).answer)
        assertEquals(Answer.Duplicate, send(director, start).answer)
        val redial = Director()
        val recording = ready.copy(stage = Stage.Recording, take = 1, elapsed = 7319)
        val status = redial.report(recording, 1, 7500, 7501)
        assertEquals(Answer.Stale, send(redial, start).answer)
        assertFalse(status.camera.permits(Action.Start, "0"))
        assertTrue(status.camera.permits(Action.Stop, ""))
        assertEquals(1, calls)
    }

    @Test fun phasesConstrainQualityPauseAndRetake() {
        assertTrue(ready.permits(Action.Quality, "1"))
        assertFalse(ready.permits(Action.Quality, "-1"))
        assertFalse(ready.permits(Action.Quality, "2"))
        assertFalse(ready.permits(Action.Start, "6"))
        assertFalse(ready.copy(standby = Standby.Microphone).permits(Action.Start, "3"))
        assertFalse(ready.permits(Action.Retake, "0"))
        assertTrue(ready.copy(outcome = Outcome.Saved).permits(Action.Retake, "3"))
        val live = ready.copy(stage = Stage.Recording)
        assertFalse(live.permits(Action.Pause, ""))
        assertTrue(live.copy(pauseEnabled = true).permits(Action.Pause, ""))
        assertFalse(live.permits(Action.Quality, "1"))
        assertFalse(live.permits(Action.Resume, ""))
        assertTrue(live.copy(stage = Stage.Paused, pauseEnabled = true).permits(Action.Resume, ""))
        assertFalse(live.copy(stage = Stage.Finalizing).permits(Action.Stop, ""))
    }

    @Test fun boundedWireAndMatchingAcknowledgment() {
        val report = director.report(ready, 1, 10, 15)
        val cmd = report.order(5, Action.Quality, "1")
        assertEquals(report, StudioWire.decode(StudioWire.encode(report)))
        assertEquals(reader to cmd, StudioWire.request(StudioWire.request(reader, cmd)))
        val ack = Ack(cmd.id, Answer.Accepted)
        assertEquals(ack, StudioWire.receipt(StudioWire.receipt(ack), cmd))
        assertThrows(Exception::class.java) { StudioWire.receipt(StudioWire.receipt(ack), cmd.copy(serial = 6)) }
        assertThrows(Exception::class.java) { StudioWire.request(StudioWire.request(reader, cmd) + "|extra") }
        assertThrows(Exception::class.java) { StudioWire.decode(StudioWire.encode(report).replace("Ready", "Bad")) }
        assertThrows(Exception::class.java) { StudioWire.decode(StudioWire.encode(report.copy(camera = ready.copy(word = Double.NaN)))) }
    }

    @Test fun cameraClockIgnoresProcessingAndCongestedSamples() {
        val clock = StudioClock()
        assertEquals(5000L, clock.sample(100, 5110, 5150, 160))
        assertEquals(5000L, clock.sample(200, 5205, 5210, 470))
        assertEquals(-1000L, StudioClock().sample(1400, 405, 405, 1410))
        val countdown = ready.copy(stage = Stage.Countdown, deadline = 8400)
        val report = director.report(countdown, 3, 5400, 5400)
        val view = RemoteView(report, 5000, 410)
        assertEquals(3, view.left(410))
        assertEquals(2, view.left(1400))
        assertEquals(0, view.left(3400))
        val live = ready.copy(stage = Stage.Recording, elapsed = 1000)
        val remote = RemoteView(report.copy(camera = live), 5000, 410)
        assertEquals(1100L, remote.duration(500))
        assertEquals(2.2, remote.position(500, 120), .001)
        val paused = RemoteView(report.copy(camera = live.copy(stage = Stage.Paused)), 5000, 410)
        assertEquals(1000L, paused.duration(2600))
        assertEquals(2.0, paused.position(2600, 120), .001)
    }
}
