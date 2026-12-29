package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test

class PromptTest {
    @Test fun countDurationAndUnicodeBreaks() {
        assertEquals(0, ScriptWords("   \n").count)
        assertEquals(3, ScriptWords("Hello,  mundo!\nनमस्ते").count)
        assertEquals(2, ScriptWords("one two three").duration(120))
        assertEquals(60, ScriptWords("word ".repeat(120)).duration(120))
    }

    @Test fun unevenDeliveryAndRefreshRateGiveTheSamePosition() {
        for (frames in listOf(1, 24, 60, 120)) {
            val reader = ReadingClock(20)
            reader.play()
            for (n in 0..frames) reader.tick(n * 1_000_000_000L / frames, 150)
            assertEquals(2.5, reader.position, 1e-6)
            assertEquals(.125f, reader.progress, 1e-6f)
            reader.tick(800_000_000L, 150)
            reader.tick(2_000_000_000L, 60)
            assertEquals(3.5, reader.position, 1e-6)
        }
    }

    @Test fun pauseResumeDoesNotCountBackgroundTime() {
        val reader = ReadingClock(6, 1.0)
        reader.play()
        reader.tick(0, 120)
        reader.tick(1_000_000_000, 120)
        reader.pause()
        reader.tick(100_000_000_000, 120)
        reader.play()
        reader.tick(200_000_000_000, 120)
        assertEquals(3.0, reader.position, .001)
        reader.tick(203_000_000_000, 120)
        assertFalse(reader.running)
        assertEquals(1f, reader.progress, 0f)
        reader.play()
        assertEquals(0.0, reader.position, 0.0)
    }

    @Test fun countdownCancellationAndTakeEventsRespectManualPause() {
        val reader = ReadingClock(100, 25.0)
        reader.play()
        reader.recordingChanged(Stage.Idle, Stage.Countdown)
        assertFalse(reader.running)
        reader.recordingChanged(Stage.Countdown, Stage.Idle)
        assertFalse(reader.running)
        reader.recordingChanged(Stage.Idle, Stage.Starting)
        assertFalse(reader.running)
        reader.recordingChanged(Stage.Starting, Stage.Recording)
        assertTrue(reader.running)
        reader.pause()
        reader.recordingChanged(Stage.Recording, Stage.Recording)
        assertFalse(reader.running)
        reader.play()
        reader.recordingChanged(Stage.Recording, Stage.Finalizing)
        assertFalse(reader.running)
        assertEquals(25.0, reader.position, 0.0)
    }

    @Test fun lineSpacingAndWrappingAreReversibleAcrossBlankLines() {
        val words = ScriptWords("one two\n\nthree four")
        val map = LineMap(words, { if (it < 8) 0 else 2 }, { 15f + it * 50f })
        assertEquals(65f, map.y(1.0), .01f)
        assertEquals(1.5, map.word(map.y(1.5)), .001)
        assertEquals(115f, map.y(4.0), .01f)
        assertEquals(0.0, map.word(-5f), 0.0)
        val single = LineMap(words, { 0 }, { 8f })
        assertEquals(8f, single.y(2.5), 0f)
        assertEquals(0.0, single.word(400f), 0.0)
    }

    @Test fun manualSeekingAndOverlayStayInsideBounds() {
        val clock = ReadingClock(30)
        clock.seek(-9.0)
        assertEquals(0f, clock.progress, 0f)
        clock.seek(60.0)
        assertEquals(1f, clock.progress, 0f)
        val off = Overlay(-1f, 2f, .01f, .4f)
        assertEquals(Overlay(0f, .6f, .25f, .4f), off.bounded(.25f, .2f))
        assertEquals(Overlay(0f, 0f, 1f, 1f), off.bounded(2f, 4f))
    }
}
