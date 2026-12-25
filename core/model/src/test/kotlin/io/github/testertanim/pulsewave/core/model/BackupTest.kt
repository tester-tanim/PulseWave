package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTest {

    private val song = SongKey("/music", "a.mp3", 100, "আমার গান", "Someone", 60_000)

    @Test
    fun prefersTheSamePlace() {
        val library = listOf("copy" to song.copy(folder = "/other"), "same" to song)
        assertEquals(listOf("same"), findSongs(listOf(song), library))
    }

    @Test
    fun findsAMovedFile() {
        val moved = song.copy(folder = "/sd", title = "Edited")
        assertEquals(listOf("moved"), findSongs(listOf(song), listOf("moved" to moved)))
    }

    @Test
    fun findsARenamedFileByTitleArtistAndLength() {
        val renamed = song.copy(fileName = "b.flac", sizeBytes = 9, artist = "SOMEONE", durationMs = 61_000)
        val longer = renamed.copy(fileName = "live.flac", durationMs = 90_000)
        assertEquals(
            listOf("renamed"),
            findSongs(listOf(song), listOf("live" to longer, "renamed" to renamed)),
        )
    }

    @Test
    fun givesNullForASongThatIsNotThere() {
        val library = listOf("other" to song.copy(fileName = "x.mp3", title = "Else"))
        assertEquals(listOf(null), findSongs(listOf(song), library))
    }
}
