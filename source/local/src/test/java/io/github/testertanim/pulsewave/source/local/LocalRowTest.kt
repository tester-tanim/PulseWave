package io.github.testertanim.pulsewave.source.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalRowTest {
    private val row = LocalRow(
        id = 7,
        stamp = "s",
        title = "আমার সোনার বাংলা",
        artist = "<unknown>",
        albumId = 3,
        album = "  ",
        albumArtist = null,
        year = 0,
        genre = "<unknown>",
        track = 0,
        durationMs = -1,
        uri = "content://media/external/audio/media/7",
        coverUri = "content://media/external/audio/albumart/3",
        mimeType = "audio/mpeg",
        dateAddedSeconds = 12,
        path = "/storage/emulated/0/Music/anthem.mp3",
        sizeBytes = 100,
    )

    @Test
    fun `missing tags become null and Bangla titles are kept`() {
        val song = row.toScannedSong()

        assertEquals("7", song.sourceId)
        assertEquals("আমার সোনার বাংলা", song.title)
        assertEquals(emptyList<String>(), song.artists)
        assertNull(song.album)
        assertNull(song.genre)
        assertNull(song.trackNumber)
        assertEquals(0, song.durationMs)
        assertEquals(12_000, song.addedAtMs)
    }

    @Test
    fun `the path gives the folder and file name`() {
        val song = row.copy(title = null).toScannedSong()

        assertEquals("/storage/emulated/0/Music", song.folder)
        assertEquals("anthem.mp3", song.fileName)
        assertEquals("anthem", song.title)
    }

    @Test
    fun `several artists are split on semicolons only`() {
        val song = row.copy(artist = "Earth, Wind & Fire; AC/DC ; ").toScannedSong()

        assertEquals(listOf("Earth, Wind & Fire", "AC/DC"), song.artists)
    }

    @Test
    fun `album details, disc and track are read`() {
        val song = row.copy(album = "Album", year = 1999, track = 2005).toScannedSong()

        assertEquals("3", song.album?.sourceId)
        assertEquals(1999, song.album?.year)
        assertEquals(2, song.discNumber)
        assertEquals(5, song.trackNumber)
    }
}
