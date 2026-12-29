package app.cuelens

import app.cuelens.data.Chapter
import app.cuelens.data.Organization
import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptEditorTest {
    private val chapters = Organization(chapters = listOf(Chapter(0, "Start"), Chapter(6, "Next")))

    @Test fun insertionPreservesLaterChapter() {
        val updated = chapters.rebase("First Next", "First line Next")
        assertEquals(listOf(0, 11), updated.chapters.map { it.offset })
        assertEquals(chapters, updated.rebase("First line Next", "First Next"))
    }

    @Test fun replacingOrClearingTextClampsAnchors() {
        assertEquals(listOf(0, 0), chapters.rebase("First Next", "").chapters.map { it.offset })
        assertEquals(listOf(0, 2), chapters.rebase("First Next", "FiXXt").chapters.map { it.offset })
    }
}
