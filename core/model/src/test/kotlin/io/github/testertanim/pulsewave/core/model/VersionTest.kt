package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {

    private fun version(text: String) = requireNotNull(Version.parse(text))

    @Test
    fun comparesNumberByNumber() {
        assertTrue(version("1.10.0") > version("1.9.9"))
        assertTrue(version("v2.0") > version("1.99.99"))
        assertTrue(version("1.0.1") > version("1.0"))
        assertEquals(0, version("1.0").compareTo(version("v1.0.0")))
    }

    @Test
    fun refusesAnythingElse() {
        assertNull(Version.parse(""))
        assertNull(Version.parse("latest"))
        assertNull(Version.parse("1.2.0-beta"))
        assertNull(Version.parse("1..2"))
        assertNull(Version.parse("1.-2"))
    }
}
