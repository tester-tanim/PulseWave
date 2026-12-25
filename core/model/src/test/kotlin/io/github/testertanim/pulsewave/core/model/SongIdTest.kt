package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SongIdTest {
    @Test
    fun `carries its source`() {
        val id = SongId.of("local", "42")

        assertEquals("local:42", id.value)
        assertEquals("local", id.source)
        assertEquals("42", id.sourceId)
    }

    @Test
    fun `keeps colons that belong to the source's own ID`() {
        assertEquals("a:b", SongId("jellyfin:a:b").sourceId)
    }

    @Test
    fun `rejects an ID without both parts`() {
        listOf("42", ":42", "local:").forEach {
            assertThrows(IllegalArgumentException::class.java) { SongId(it) }
        }
    }
}
