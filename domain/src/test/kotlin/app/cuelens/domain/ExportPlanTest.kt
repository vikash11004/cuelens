package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test

class ExportPlanTest {
    @Test fun matchingFramesPreserveTheFullTrack() {
        for (degrees in listOf(0, 90, 180, 270)) {
            val source = Framing(FrameSize(1920, 1080), degrees).display
            val ratio = if (degrees % 180 == 0) CanvasRatio.Wide else CanvasRatio.Vertical
            assertTrue(ExportPlan(source, ratio).copyOnly)
            assertTrue(ExportPlan(source, CanvasRatio.Original).copyOnly)
        }
    }

    @Test fun everyPresetFillsUsingOnlySourcePixels() {
        for (size in listOf(FrameSize(3840,2160), FrameSize(1080,1920), FrameSize(640,480))) {
            for (ratio in CanvasRatio.entries) for (zoom in listOf(100,145,300)) {
                val plan = ExportPlan(size, ratio, zoom, 720)
                val crop = plan.visible
                assertTrue(crop.left >= 0 && crop.top >= 0)
                assertEquals(size.width.toFloat(), crop.left * 2 + crop.width, .001f)
                assertEquals(size.height.toFloat(), crop.top * 2 + crop.height, .001f)
                assertEquals(crop.width / crop.height, plan.output.aspect, .001f)
                assertEquals(ratio.size?.ratio ?: size.ratio, plan.output.ratio)
                assertTrue(minOf(plan.output.width, plan.output.height) <= 720)
                if (zoom > 100) assertFalse(plan.copyOnly)
            }
        }
    }

    @Test fun namesCannotEscapeTheGalleryOrHideExtensions() {
        assertEquals("Take 2.mp4", movieFilename(" Take 2.MP4 "))
        for (bad in listOf("../tmp", ".mp4", " ", "x\\z", "aa:bb", "a\nb", "a\u202eb", "🌙".repeat(80))) {
            assertNull(movieFilename(bad))
        }
    }
}
