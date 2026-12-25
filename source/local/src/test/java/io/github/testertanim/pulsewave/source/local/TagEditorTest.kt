package io.github.testertanim.pulsewave.source.local

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class TagEditorTest {

    private val file = mapOf(
        "TITLE" to arrayOf("আমার গান"),
        "ARTIST" to arrayOf("One", "Two"),
        "GENRE" to arrayOf("Folk"),
        "REPLAYGAIN_TRACK_GAIN" to arrayOf("-3 dB"),
    )

    @Test
    fun showsSeveralValuesInOneLine() {
        val tags = file.toSongTags()
        assertEquals("আমার গান", tags.title)
        assertEquals("One; Two", tags.artist)
        assertEquals("", tags.album)
    }

    @Test
    fun leavesWhatWasNotEditedAlone() {
        val changed = file.changedTo(file.toSongTags().copy(title = "New "))
        assertArrayEquals(arrayOf("New"), changed["TITLE"])
        assertSame(file["ARTIST"], changed["ARTIST"])
        assertSame(file["REPLAYGAIN_TRACK_GAIN"], changed["REPLAYGAIN_TRACK_GAIN"])
    }

    @Test
    fun splitsArtistsAndRemovesEmptiedTags() {
        val changed = file.changedTo(file.toSongTags().copy(artist = "Three;Four; ", genre = " "))
        assertArrayEquals(arrayOf("Three", "Four"), changed["ARTIST"])
        assertFalse("GENRE" in changed)
    }
}
