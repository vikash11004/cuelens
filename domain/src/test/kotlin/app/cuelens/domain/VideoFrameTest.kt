package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test

class VideoFrameTest {
    private val hd = FrameSize(1920, 1080)

    @Test fun allQuarterTurnsPreservePixelsAndAspect() {
        for (size in listOf(hd, FrameSize(3840, 2160), FrameSize(1280, 720), FrameSize(2560, 1440))) {
            for (angle in listOf(0, 90, 180, 270)) {
                val frame = Framing(size, angle)
                assertEquals(if (angle % 180 == 0) "16:9" else "9:16", frame.display.ratio)
                assertEquals(size, frame.display.rotated((360 - angle) % 360))
            }
        }
        assertEquals("3:4", FrameSize(640, 480).rotated(270).ratio)
        assertEquals("3:2", FrameSize(720, 480).ratio)
    }

    @Test fun lockedTargetOutlivesSensorAndDisplayChanges() {
        assertEquals(3, recordingTarget(3, null, null))
        val locked = recordingTarget(0, cameraRotation(270, null), null)
        assertEquals(1, locked)
        for (rotation in 0..3) assertEquals(locked, recordingTarget(rotation, 3, locked))
        assertEquals(3, recordingTarget(1, 3, null))
    }

    @Test fun mismatchedPreviewIsCroppedOnOnlyOneAxis() {
        val preview = FrameSize(1440, 1080)
        assertEquals(Crop(0f, 135f, 1440f, 810f), preview.centerCrop(hd))
        assertEquals(Crop(135f, 0f, 810f, 1440f), preview.rotated(90).centerCrop(hd.rotated(90)))
        assertEquals(Crop(240f, 0f, 1440f, 1080f), hd.centerCrop(preview))
        assertTrue(preview.centerCrop(hd).trimsEdges())
        assertFalse(FrameSize(1280, 720).centerCrop(hd).trimsEdges())
    }

    @Test fun metadataCanDescribeRotatedPixelsOrAContainerTransform() {
        val expected = Framing(hd, 270)
        assertTrue(expected.matches(Framing(hd.rotated(90), 0)))
        assertTrue(expected.matches(Framing(hd, 270)))
        assertFalse(expected.matches(Framing(hd, 90)))
        assertFalse(expected.matches(Framing(hd, 0)))
        assertFalse(expected.matches(Framing(FrameSize(1280, 720), 270)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidRotationIsNotReportedAsLandscape() { Framing(hd, 45) }

    @Test(expected = IllegalArgumentException::class)
    fun invalidTrackDimensionsAreRejected() { FrameSize(0, 1080) }
}
