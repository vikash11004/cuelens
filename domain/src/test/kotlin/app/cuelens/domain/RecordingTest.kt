package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test

class RecordingTest {
    private val fps30 = FrameRate(30, 30)
    private val fps60 = FrameRate(60, 60)
    private val uhd = VideoMode("rear", 3840, 2160, fps30, VideoCodec.AVC,
        "test", true, 60_000_000, true)

    @Test fun neverCombinePeakRateAndPeakResolution() {
        val mode = uhd.copy(rate = fps60)
        assertFalse(VideoPolicy.eligible(mode, setOf(fps30), 0, true, true, false))
        assertFalse(VideoPolicy.eligible(mode, setOf(fps60), 33_333_334, true, true, false))
        assertTrue(VideoPolicy.eligible(uhd, setOf(fps30), 33_333_334, true, true, false))
    }

    @Test fun completeSessionAndMatchingFormatRequired() {
        fun eligible(format: Boolean, session: Boolean, rejected: Boolean) =
            VideoPolicy.eligible(uhd, setOf(fps30), 0, format, session, rejected)
        assertFalse(eligible(false, true, false))
        assertFalse(eligible(true, false, false))
        assertFalse(eligible(true, true, true))
        assertTrue(eligible(true, true, false))
    }

    @Test fun variableRateIsNeverAdvertisedAsFixed() {
        val variable = FrameRate(15, 30)
        assertFalse(VideoPolicy.eligible(uhd, setOf(variable), 0, true, true, false))
        assertTrue(VideoPolicy.eligible(uhd.copy(rate = variable), setOf(variable), 0, true, true, false))
        assertEquals("15–30", variable.toString())
    }

    @Test fun highestPrefersProvenPerformanceAndConservativeRate() {
        val qhd = uhd.copy(width = 2560, height = 1440, codec = VideoCodec.HEVC)
        val uncertain = uhd.copy(performanceConfirmed = false)
        val fast = uhd.copy(rate = fps60)
        assertEquals(qhd, VideoPolicy.automatic(listOf(uncertain, qhd)).first())
        assertEquals(uhd, VideoPolicy.automatic(listOf(fast, qhd, uhd)).first())
        assertTrue(VideoPolicy.automatic(listOf(uncertain.copy(rate = fps60))).isEmpty())
        assertTrue(VideoPolicy.automatic(emptyList()).isEmpty())
    }

    @Test fun softwareFallbackIsBoundedAndNeverPreferred() {
        fun eligible(mode: VideoMode) = VideoPolicy.eligible(mode, setOf(mode.rate), 0, true, true, false)
        val fallback = uhd.copy(width = 1280, height = 720, hardware = false)
        assertTrue(eligible(fallback))
        assertFalse(eligible(fallback.copy(codec = VideoCodec.HEVC)))
        assertFalse(eligible(fallback.copy(rate = fps60)))
        assertFalse(eligible(uhd.copy(hardware = false)))
        assertEquals(uhd, VideoPolicy.automatic(listOf(fallback, uhd)).first())
    }

    @Test fun storageCalculationsUseLongsAndKeepFinalizationReserve() {
        assertEquals(459_979_200L, uhd.bytesPerMinute(true))
        assertEquals(459_000_000L, uhd.bytesPerMinute(false))
        assertEquals(510_000_000L, uhd.bytesPerMinute(false, 500_000_000L))
        assertEquals(SpaceLevel.Stop, uhd.space(80_000_000, false, 500_000_000L))
        val reserve = uhd.reserve(true)
        assertEquals(SpaceLevel.Stop, uhd.space(reserve, true))
        assertEquals(SpaceLevel.Warn, uhd.space(reserve + 1, true))
        assertEquals(SpaceLevel.Ok, uhd.space(Long.MAX_VALUE, true))
        assertEquals(100_000_000, VideoPolicy.targetBitrate(2160, 60))
    }

    @Test fun measuredThroughputRespectsVariableRatesAndMinimumDuration() {
        assertTrue(uhd.missedTarget(133, 6_996_000))
        assertFalse(uhd.copy(rate = FrameRate(15, 30)).missedTarget(133, 6_996_000))
        assertFalse(uhd.missedTarget(2, 180_000))
        assertFalse(uhd.missedTarget(295, 10_000_000))
        assertFalse(uhd.missedTarget(0, 0))
    }

    @Test fun retryingPublicationNeverEnablesASecondWriter() {
        val take = Take()
        assertTrue(take.retrySave())
        assertFalse(take.countdown())
        assertFalse(take.retrySave())
        assertTrue(take.finish())
        assertTrue(take.countdown())
    }

    @Test fun duplicateEventsCannotStartTwoTakesOrPublishTwice() {
        val take = Take()
        assertFalse(take.start())
        assertFalse(take.stop())
        assertTrue(take.countdown())
        assertFalse(take.countdown())
        assertTrue(take.start())
        assertTrue(take.started())
        assertEquals(Stage.Recording, take.stage)
        assertTrue(take.stop())
        assertFalse(take.stop())
        assertFalse(take.countdown())
        assertTrue(take.finish())
        assertFalse(take.finish())
        assertTrue(take.countdown())
    }

    @Test fun cancelAndLossDuringPreparationAllowRecoveryWithoutLateStart() {
        val take = Take()
        take.countdown()
        take.stop()
        assertEquals(Stage.Idle, take.stage)
        assertFalse(take.start())
        take.countdown()
        take.start()
        take.stop()
        assertFalse(take.started())
        assertEquals(Stage.Finalizing, take.stage)
        take.finish()
        assertTrue(take.countdown())
        assertTrue(take.start())
        assertTrue(take.started())
    }
}
