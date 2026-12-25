package io.github.testertanim.pulsewave.lyrics

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcParserTest {

    private fun synced(text: String) = (parseLyrics(text) as Lyrics.Synced).lines

    @Test
    fun readsTimesInTenthsHundredthsAndThousandths() {
        val lines = synced("[00:01.5]a\n[00:02.05]b\n[01:03.250]c\n[00:04]d\n[00:05:50]e")

        assertEquals(listOf(1_500L, 2_050L, 4_000L, 5_500L, 63_250L), lines.map { it.timeMs })
        assertEquals(listOf("a", "b", "d", "e", "c"), lines.map { it.text })
    }

    @Test
    fun aLineWithSeveralTimesIsSungSeveralTimes() {
        val lines = synced("[00:30.00][00:10.00]again\n[00:20.00]between")

        assertEquals(listOf("again", "between", "again"), lines.map { it.text })
    }

    @Test
    fun aPositiveOffsetShowsTheWordsSooner() {
        val lines = synced("[offset:+500]\n[00:00.20]first\n[00:10.00]second")

        assertEquals(listOf(0L, 9_500L), lines.map { it.timeMs })
    }

    @Test
    fun leavesOutFileFactsAndWordTimes() {
        val lines = synced("\uFEFF[ar:Someone]\n[ti:Song]\n[00:01.00]<00:01.00>one <00:01.50>two")

        assertEquals(listOf(LyricLine(1_000, "one two")), lines)
    }

    @Test
    fun keepsEmptyTimedLinesAsGaps() {
        assertEquals(listOf("a", "", "b"), synced("[00:01.00]a\n[00:02.00]\n[00:03.00]b").map { it.text })
    }

    @Test
    fun wordsWithoutTimesArePlainAndKeepTheirBrackets() {
        val lyrics = parseLyrics("[Chorus]\nআমার সোনার বাংলা\n\n[Verse 2: Someone]\n")

        assertEquals(Lyrics.Plain("[Chorus]\nআমার সোনার বাংলা\n\n[Verse 2: Someone]"), lyrics)
    }

    @Test
    fun nothingToShowIsNull() {
        assertNull(parseLyrics(""))
        assertNull(parseLyrics("[ar:Someone]\n[00:01.00]\n"))
    }

    @Test
    fun readsUtf8Utf16AndOlderWindowsFiles() {
        val text = "[00:01.00]নদীর গান"

        assertEquals(text, decodeLyricsFile(text.toByteArray()))
        assertEquals(text, decodeLyricsFile(byteArrayOf(-17, -69, -65) + text.toByteArray()))
        assertEquals(text, decodeLyricsFile(byteArrayOf(-1, -2) + text.toByteArray(Charsets.UTF_16LE)))
        val windows = "café".toByteArray(Charset.forName("windows-1252"))
        assertEquals("café", decodeLyricsFile(windows))
    }

    @Test
    fun findsTheLineBeingSung() {
        val lines = listOf(LyricLine(1_000, "a"), LyricLine(2_000, "b"), LyricLine(3_000, "c"))

        assertEquals(-1, lines.lineAt(999))
        assertEquals(0, lines.lineAt(1_000))
        assertEquals(1, lines.lineAt(2_999))
        assertEquals(2, lines.lineAt(60_000))
        assertEquals(-1, emptyList<LyricLine>().lineAt(5))
    }
}
