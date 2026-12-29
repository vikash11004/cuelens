package app.cuelens.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FoundationTest {
    @Test fun appearanceDefaultsAndRoundTrips() {
        assertEquals(Appearance.System, Appearance.decode(null))
        Appearance.entries.forEach { assertEquals(it, Appearance.decode(it.key)) }
        assertThrows(NoSuchElementException::class.java) { Appearance.decode("unknown") }
    }

    @Test fun missingDeclarationAlwaysBlocksRequest() {
        assertEquals(Access.Undeclared, accessFor(false, true, true, true))
        assertEquals(Access.Undeclared, accessFor(false, false, false, false))
    }

    @Test fun permissionTransitionsAreExplicit() {
        assertEquals(Access.Explain, accessFor(true, false, false, false))
        assertEquals(Access.ExplainAgain, accessFor(true, false, true, true))
        assertEquals(Access.OpenSettings, accessFor(true, false, false, true))
        assertEquals(Access.Granted, accessFor(true, true, false, true))
    }
}
