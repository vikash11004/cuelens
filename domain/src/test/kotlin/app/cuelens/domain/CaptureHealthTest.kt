package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test

class CaptureHealthTest {
    @Test fun sustainedSilenceAndSignalRecoveryAreSeparateFromPermission() {
        val health = CaptureHealth()
        health.update(3_000_000_000, 1_000_000, null)
        assertFalse(health.quiet)
        health.update(3_000_000_000, 1_000_000, 0.0)
        assertTrue(health.quiet)
        assertEquals(20_000_000L, health.bytesPerMinute)
        health.update(4_000_000_000, 1_500_000, 0.001)
        health.update(6_999_999_999, 1_600_000, 0.0)
        assertFalse(health.quiet)
        health.update(7_000_000_000, 1_600_000, 0.0)
        assertTrue(health.quiet)
    }

    @Test fun timingGuardChecksBothEndsAndAllowsMissingDuration() {
        val video = TrackTiming(0, 10_000_000)
        assertFalse(video.differsFrom(TrackTiming(50_000, 10_000_000)))
        assertTrue(video.differsFrom(TrackTiming(50_001, 9_950_000)))
        assertTrue(video.differsFrom(TrackTiming(0, 9_949_999)))
        assertFalse(video.differsFrom(TrackTiming(0, 0)))
        assertFalse(video.differsFrom(TrackTiming(-1, 1)))
    }

    @Test fun diagonalAndUnknownOrientationHoldLastReliableDirection() {
        assertNull(cameraRotation(-1, null))
        assertEquals(0, cameraRotation(359, 1))
        assertEquals(0, cameraRotation(44, 0))
        assertEquals(3, cameraRotation(90, 0))
        assertEquals(3, cameraRotation(132, 3))
        assertEquals(2, cameraRotation(180, 3))
        assertEquals(1, cameraRotation(270, 2))
        assertEquals(1, cameraRotation(-1, 1))
    }

    @Test fun focusRejectsTapsOnFitCenterLetterboxing() {
        assertTrue(fitsPreview(200f, 300f, 400, 600, 9f / 16))
        assertFalse(fitsPreview(10f, 300f, 400, 600, 9f / 16))
        assertFalse(fitsPreview(300f, 8f, 600, 400, 16f / 9))
        assertTrue(fitsPreview(300f, 200f, 600, 400, 16f / 9))
        assertFalse(fitsPreview(0f, 0f, 0, 0, 1f))
    }

    @Test fun rateEvidenceNeedsEnoughVideoTime() {
        assertFalse(VideoSample(2, 10_000).reliable())
        assertNull(VideoSample(4, 0).fps)
        val sample = VideoSample(300, 10_000_000)
        assertTrue(sample.reliable())
        assertEquals(30.0, checkNotNull(sample.fps), 0.001)
    }
}
