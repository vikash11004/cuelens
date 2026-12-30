package app.cuelens

import app.cuelens.domain.ReadingClock
import app.cuelens.domain.Stage
import org.junit.Assert.*
import org.junit.Test

class ReaderTest {
    @Test fun manualOverrideSurvivesHeartbeatsUntilResync() {
        val reader = Reader(ReadingClock(100))
        reader.sync(Stage.Recording)
        reader.follow(5.0, true, reset = true)
        reader.pause()
        reader.seek(11.0)
        reader.follow(8.0, true)
        assertFalse(reader.playing)
        assertEquals(11.0, reader.word, 0.0)
        reader.follow(13.0, true, reset = true)
        assertTrue(reader.playing)
        assertEquals(13.0, reader.word, 0.0)
        reader.sync(Stage.Paused)
        reader.follow(15.0, false)
        assertEquals(15.0, reader.word, 0.0)
        assertFalse(reader.playing)
    }

    @Test fun countdownStartsOnceAndResumeDoesNotRepeatIt() {
        val reader = Reader(ReadingClock(80))
        reader.toggle(3)
        reader.frame(1, 120)
        reader.frame(2_900_000_001, 120)
        assertEquals(1, reader.countdown)
        assertEquals(0.0, reader.word, 0.0)
        reader.frame(3_000_000_001, 120)
        reader.frame(4_000_000_001, 120)
        assertEquals(2.0, reader.word, .001)
        reader.pause()
        reader.toggle(3)
        assertTrue(reader.playing)
        assertEquals(0, reader.countdown)
    }

    @Test fun recordingOwnsTheCountdownAndFinalizationPausesReading() {
        val reader = Reader(ReadingClock(4))
        reader.toggle(5)
        reader.sync(Stage.Countdown)
        reader.toggle(5)
        assertEquals(0, reader.countdown)
        reader.sync(Stage.Starting)
        assertFalse(reader.playing)
        reader.sync(Stage.Recording)
        assertTrue(reader.playing)
        reader.frame(1, 120)
        reader.frame(1_000_000_001, 120)
        reader.sync(Stage.Finalizing)
        assertFalse(reader.playing)
        assertEquals(2.0, reader.word, .001)
        reader.sync(Stage.Idle)
        assertFalse(reader.playing)
    }
}
