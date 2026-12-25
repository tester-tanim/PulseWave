package io.github.testertanim.pulsewave.source.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalRowTest {
    private val row = LocalRow(
        id = 7,
        title = "আমার সোনার বাংলা",
        displayName = "anthem.mp3",
        artist = "<unknown>",
        album = "  ",
        durationMs = -1,
        uri = "content://media/external/audio/media/7",
        coverUri = null,
    )

    @Test
    fun `missing tags become null and Bangla titles are kept`() {
        val song = row.toSong()

        assertEquals("local:7", song.id.value)
        assertEquals("আমার সোনার বাংলা", song.title)
        assertNull(song.artist)
        assertNull(song.album)
        assertEquals(0, song.durationMs)
    }

    @Test
    fun `a file without a title uses its name`() {
        assertEquals("anthem", row.copy(title = null).toSong().title)
    }
}
