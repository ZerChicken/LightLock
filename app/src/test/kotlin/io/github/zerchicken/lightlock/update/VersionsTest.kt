package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test
    fun comparesNumericallyNotAsText() {
        assertTrue(Versions.compare("0.9", "0.18")!! < 0)
        assertTrue(Versions.compare("1.0", "0.99")!! > 0)
        assertEquals(0, Versions.compare("0.18", "0.18"))
    }

    @Test
    fun theDevSuffixDoesNotCount() {
        assertEquals(0, Versions.compare("0.18-dev", "0.18"))
    }

    @Test
    fun malformedVersionsGiveNull() {
        assertNull(Versions.parse("0.18.1"))
        assertNull(Versions.parse("abc"))
        assertNull(Versions.parse("-1.0"))
        assertNull(Versions.parse(""))
        assertNull(Versions.compare("0.1", "x"))
    }
}
