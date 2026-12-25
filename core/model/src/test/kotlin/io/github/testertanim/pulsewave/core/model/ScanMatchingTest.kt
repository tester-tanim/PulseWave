package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanMatchingTest {

    private fun known(
        number: Int,
        name: String = "song$number.mp3",
        size: Long = number * 100L,
        available: Boolean = true,
    ) = KnownFile("local:$number", "$number", "v1", available, "/music", name, size)

    private fun stamp(number: Int, version: String = "v1") = FileStamp("$number", version)

    private fun song(
        number: Int,
        name: String = "song$number.mp3",
        size: Long = number * 100L,
        folder: String = "/music",
    ) = ScannedSong(
        "$number", "v2", name, emptyList(), null, null, null, null, 1000,
        "content://$number", null, 0, folder, name, size,
    )

    @Test
    fun `only new and changed files are read`() {
        val toRead = filesToRead(
            known = listOf(known(1), known(2)),
            found = listOf(stamp(1), stamp(2, "v2"), stamp(3)),
        )

        assertEquals(listOf("2", "3"), toRead)
    }

    @Test
    fun `a vanished file is missing, not forgotten`() {
        val changes = matchScan(listOf(known(1), known(2)), listOf(stamp(1)), emptyList())

        assertEquals(listOf("local:2"), changes.missing)
        assertEquals(emptyList<String>(), changes.retired)
    }

    @Test
    fun `an unchanged file that comes back is marked returned`() {
        val changes = matchScan(listOf(known(1, available = false)), listOf(stamp(1)), emptyList())

        assertEquals(listOf("local:1"), changes.returned)
        assertEquals(emptyList<String>(), changes.missing)
    }

    @Test
    fun `edited tags keep the same song`() {
        val changes = matchScan(
            listOf(known(1)),
            listOf(stamp(1, "v2")),
            listOf(song(1, size = 999)),
        )

        assertEquals(mapOf("1" to "local:1"), changes.matched)
    }

    @Test
    fun `a new number for the same file keeps the song's ID`() {
        val changes = matchScan(
            listOf(known(1, available = false)),
            listOf(stamp(50, "v2")),
            listOf(song(50, name = "song1.mp3", size = 100)),
        )

        assertEquals(mapOf("50" to "local:1"), changes.matched)
        assertEquals(emptyList<String>(), changes.missing)
    }

    @Test
    fun `a file with the same name in another folder is a new song`() {
        val changes = matchScan(
            listOf(known(1)),
            listOf(stamp(50, "v2")),
            listOf(song(50, name = "song1.mp3", size = 100, folder = "/other")),
        )

        assertEquals(emptyMap<String, String>(), changes.matched)
        assertEquals(listOf("local:1"), changes.missing)
    }

    @Test
    fun `a number reused by a different file does not take over the old song`() {
        val changes = matchScan(
            listOf(known(1)),
            listOf(stamp(1, "v2")),
            listOf(song(1, name = "other.mp3", size = 555)),
        )

        assertEquals(emptyMap<String, String>(), changes.matched)
        assertEquals(listOf("local:1"), changes.missing)
        assertEquals(listOf("local:1"), changes.retired)
    }
}
