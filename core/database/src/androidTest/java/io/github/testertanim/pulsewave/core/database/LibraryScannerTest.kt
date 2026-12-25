package io.github.testertanim.pulsewave.core.database

import android.util.Log
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import io.github.testertanim.pulsewave.core.model.FileStamp
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.ScannedAlbum
import io.github.testertanim.pulsewave.core.model.ScannedSong
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LibraryScannerTest {

    private class FakeSource : MusicSource {
        override val name = "local"
        var songs = listOf<ScannedSong>()
        var lastRead = listOf<String>()

        override suspend fun files() = songs.map { FileStamp(it.sourceId, it.stamp) }

        override suspend fun read(sourceIds: List<String>): List<ScannedSong> {
            lastRead = sourceIds
            val wanted = sourceIds.toSet()
            return songs.filter { it.sourceId in wanted }
        }
    }

    private lateinit var database: PulseWaveDatabase
    private lateinit var scanner: LibraryScanner
    private val source = FakeSource()

    @Before
    fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, PulseWaveDatabase::class.java).build()
        scanner = LibraryScanner(database)
    }

    @After
    fun close() = database.close()

    private fun song(
        number: Int,
        artists: List<String> = listOf("Artist"),
        album: String = "Album",
        genre: String? = "Pop",
        folder: String = "/storage/emulated/0/Music",
        stamp: String = "v1",
        fileName: String = "song$number.mp3",
    ) = ScannedSong(
        sourceId = "$number",
        stamp = stamp,
        title = "Song $number",
        artists = artists,
        album = ScannedAlbum(album, album, null, 2001, "content://art/$album"),
        genre = genre,
        trackNumber = number,
        discNumber = null,
        durationMs = 1000,
        uri = "content://media/$number",
        format = "audio/mpeg",
        addedAtMs = 5,
        folder = folder,
        fileName = fileName,
        sizeBytes = number * 100L,
    )

    private fun scan() = runBlocking { scanner.scan(source) }

    private fun songs(hidden: List<String> = emptyList()) = runBlocking {
        database.libraryDao().songs(hidden, "Title").first().sortedBy { it.song.id }
    }

    @Test
    fun aSecondScanReadsOnlyWhatChanged() {
        source.songs = listOf(song(1), song(2))
        assertEquals(2, scan().read)

        assertEquals(0, scan().read)

        source.songs = listOf(song(1), song(2, stamp = "v2"), song(3))
        assertEquals(2, scan().read)
        assertEquals(listOf("2", "3"), source.lastRead)
    }

    @Test
    fun aMissingFileIsKeptAndComesBackWithoutBeingRead() {
        source.songs = listOf(song(1), song(2))
        scan()

        source.songs = listOf(song(1))
        assertEquals(1, scan().missing)
        assertEquals(listOf("local:1"), songs().map { it.song.id })
        assertEquals(2, runBlocking { database.libraryDao().known("local") }.size)

        source.songs = listOf(song(1), song(2))
        assertEquals(0, scan().read)
        assertEquals(listOf("local:1", "local:2"), songs().map { it.song.id })
    }

    @Test
    fun aFileWithANewNumberKeepsItsSong() {
        source.songs = listOf(song(1))
        scan()
        source.songs = emptyList()
        scan()

        // The same file, listed again under another number.
        source.songs = listOf(song(1).copy(sourceId = "90", stamp = "v2"))
        scan()

        val only = songs().single().song
        assertEquals("local:1", only.id)
        assertEquals("90", only.sourceId)
    }

    @Test
    fun aReusedNumberDoesNotTakeOverAnOldSong() {
        source.songs = listOf(song(1))
        scan()

        source.songs = listOf(song(7, stamp = "v2").copy(sourceId = "1"))
        scan()

        assertEquals(listOf("local:1-2"), songs().map { it.song.id })
        val rows = runBlocking { database.libraryDao().known("local") }
        assertEquals(false, rows.single { it.id == "local:1" }.available)
    }

    @Test
    fun albumsArtistsAndGenresFollowTheVisibleSongs() {
        source.songs = listOf(
            song(1, artists = listOf("A", "B"), album = "X", genre = "Rock"),
            song(2, artists = listOf("a"), album = "X", genre = "Rock"),
            song(3, artists = listOf("B"), album = "Y", genre = null, folder = "/other"),
        )
        scan()
        val dao = database.libraryDao()

        runBlocking {
            assertEquals(
                mapOf("X" to 2, "Y" to 1),
                dao.albums(emptyList(), "Title").first().associate { it.album.title to it.songCount },
            )
            assertEquals(
                mapOf("A" to 2, "B" to 2),
                dao.artists(emptyList(), "Name").first().associate { it.artist.name to it.songCount },
            )
            assertEquals(listOf(GenreCount("Rock", 2)), dao.genres(emptyList(), "Name").first())
            assertEquals(
                mapOf("X" to 2),
                dao.albums(listOf("/other"), "Title").first().associate { it.album.title to it.songCount },
            )
        }
        assertEquals(listOf("local:1", "local:2"), songs(hidden = listOf("/other")).map { it.song.id })
        assertEquals("A, B", songs().first().song.artist)
    }

    @Test
    fun songsComeInTheDeviceLanguagesTitleOrder() {
        val titles = listOf("banana", "আমার গান", "Cherry", "apple")
        source.songs = titles.mapIndexed { index, title -> song(index + 1).copy(title = title) }
        scan()

        val ordered = runBlocking { database.libraryDao().songs(emptyList(), "Title").first() }

        // Case does not matter, and Bangla follows Latin.
        assertEquals(
            listOf("apple", "banana", "Cherry", "আমার গান"),
            ordered.map { it.song.title },
        )
    }

    @Test
    fun changedArtistsReplaceTheOldOnes() {
        source.songs = listOf(song(1, artists = listOf("Old")))
        scan()

        source.songs = listOf(song(1, artists = listOf("New"), stamp = "v2"))
        scan()

        val artists = runBlocking { database.libraryDao().artists(emptyList(), "Name").first() }
        assertEquals(listOf("New"), artists.map { it.artist.name })
    }

    @Test
    fun fiveThousandSongs() {
        source.songs = (1..5_000).map {
            song(it, artists = listOf("Artist ${it % 300}"), album = "Album ${it % 500}")
        }

        val first = measureTimeMillis { assertEquals(5_000, scan().read) }
        val second = measureTimeMillis { assertEquals(0, scan().read) }
        Log.i("PulseWaveTest", "5000 songs: first scan $first ms, second $second ms")

        assertEquals(5_000, songs().size)
    }
}
