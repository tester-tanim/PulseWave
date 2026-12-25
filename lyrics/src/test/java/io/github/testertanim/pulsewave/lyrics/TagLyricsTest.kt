package io.github.testertanim.pulsewave.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagLyricsTest {

    private fun uslt(encoding: Int, description: ByteArray, words: ByteArray) =
        byteArrayOf(encoding.toByte()) + "eng".toByteArray() + description + words

    @Test
    fun readsEachTextEncoding() {
        val words = "বৃষ্টির দিন"
        val end8 = byteArrayOf(0)
        val end16 = byteArrayOf(0, 0)

        assertEquals("rain", usltText(uslt(0, end8, "rain".toByteArray())))
        assertEquals(words, usltText(uslt(3, end8, words.toByteArray())))
        // UTF-16 with a byte order mark, then without.
        assertEquals(words, usltText(uslt(1, end16, words.toByteArray(Charsets.UTF_16))))
        assertEquals(words, usltText(uslt(2, end16, words.toByteArray(Charsets.UTF_16BE))))
    }

    @Test
    fun skipsTheDescriptionAndTrailingZeros() {
        val description = "a note".toByteArray(Charsets.UTF_16) + byteArrayOf(0, 0)

        val words = "la la".toByteArray(Charsets.UTF_16) + byteArrayOf(0, 0)

        assertEquals("la la", usltText(uslt(1, description, words)))
    }

    @Test
    fun aBrokenFrameGivesNothing() {
        assertNull(usltText(byteArrayOf()))
        assertNull(usltText(uslt(9, byteArrayOf(0), "x".toByteArray())))
        assertNull(usltText(uslt(0, byteArrayOf(0), byteArrayOf())))
        assertNull(usltText(uslt(1, "no end".toByteArray(Charsets.UTF_16), byteArrayOf())))
    }
}
