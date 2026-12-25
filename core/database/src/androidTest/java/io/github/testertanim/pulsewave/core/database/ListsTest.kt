package io.github.testertanim.pulsewave.core.database

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.SavedQueue
import io.github.testertanim.pulsewave.core.model.SongId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Playlists, favourites and the saved queue. */
class ListsTest {

    private lateinit var database: PulseWaveDatabase
    private lateinit var playlists: PlaylistDao
    private lateinit var queue: RoomQueueStore
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    @Before
    fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, PulseWaveDatabase::class.java).build()
        playlists = database.playlistDao()
        queue = RoomQueueStore(database.queueDao(), scope)
        runBlocking { database.libraryDao().upsertSongs(listOf("1", "2", "3").map(::song)) }
    }

    @After
    fun close() {
        scope.cancel()
        database.close()
    }

    private fun song(number: String) = SongEntity(
        id = "local:$number", source = "local", sourceId = number, stamp = "v",
        title = "Song $number", artist = null, albumId = null, genre = null, trackNo = null,
        discNo = null, durationMs = 1000, uri = "content://$number", coverUri = null,
        format = null, dateAdded = 0, available = true, folder = "/music",
        fileName = "$number.mp3", sizeBytes = 1,
    )

    private fun ids(vararg numbers: Int) = numbers.map { "local:$it" }

    private suspend fun songsOf(playlist: Long) = playlists.songs(playlist).first().map { it.song.id }

    private suspend fun create(name: String) = playlists.create(PlaylistEntity(name = name, createdAt = 0))

    @Test
    fun aPlaylistKeepsItsOrderAndHoldsASongOnce() = runBlocking {
        val id = create("Mine")

        assertEquals(2, playlists.add(id, ids(2, 1)))
        assertEquals(1, playlists.add(id, ids(1, 3)))
        assertEquals(ids(2, 1, 3), songsOf(id))

        playlists.reorder(id, ids(3, 2, 1))
        assertEquals(ids(3, 2, 1), songsOf(id))

        playlists.remove(id, "local:2")
        assertEquals(ids(3, 1), songsOf(id))
    }

    @Test
    fun restoringABackupTwiceAddsEverythingOnce() = runBlocking {
        val mine = create("Mine")
        playlists.add(mine, ids(3))
        val backup = database.backupDao()

        repeat(2) {
            backup.restore(
                playlists = listOf(
                    RestoredPlaylist("Mine", 5, ids(1, 3)),
                    RestoredPlaylist("Other", 6, ids(2)),
                ),
                favourites = listOf(FavouriteEntity("local:2", 7)),
                plays = listOf(PlayEntity("local:1", 8, 900)),
            )
        }

        val saved = backup.lists()
        assertEquals(listOf("Mine", "Other"), saved.playlists.map { it.name }.sorted())
        assertEquals(ids(3, 1), songsOf(mine))
        assertEquals(ids(2), saved.favourites.map { it.songId })
        assertEquals(1, saved.plays.size)
    }

    @Test
    fun lyricsKeepTheirTextWhenTheTimingChanges() = runBlocking {
        val dao = database.lyricsDao()
        // Lyrics from the file have only their timing saved.
        dao.setOffset("local:1", 500)
        assertEquals(LyricsEntity("local:1", null, null, 500, null), dao.saved("local:1").first())

        val saved = LyricsEntity("local:2", "[00:01.00]x", "x", 0, "lrclib")
        dao.save(saved)
        dao.setOffset("local:2", -250)
        assertEquals(saved.copy(offsetMs = -250), dao.saved("local:2").first())
        dao.remove("local:2")
        assertNull(dao.saved("local:2").first())
        assertEquals("Song 1", dao.describe("local:1")?.title)
    }

    @Test
    fun onlyPlaysThatLastFmTakesAreKeptForIt() = runBlocking {
        val dao = database.scrobbleDao()
        val song = SongEntity(
            "local:90", "local", "90", "s", "Long", "Artist", null, null, null, null, 200_000,
            "content://90", null, null, 1, true, "/m", "90.mp3", 1,
        )
        database.libraryDao().upsertSongs(
            listOf(
                song,
                song.copy(id = "local:91", sourceId = "91", artist = null),
                song.copy(id = "local:92", sourceId = "92", durationMs = 20_000),
            ),
        )
        listOf("local:90", "local:91", "local:92", "local:gone").forEachIndexed { index, id ->
            dao.add(id, playedAt = index + 1L)
        }
        // The same play reported again at its end.
        dao.add("local:90", playedAt = 1)

        assertEquals(listOf(ScrobbleEntity(1, "Long", "Artist", null, 200_000)), dao.oldest(50))
        dao.remove(listOf(1))
        assertEquals(0, dao.waiting().first())
    }

    @Test
    fun aMissingFileStaysInItsPlaylist() = runBlocking {
        val id = create("Mine")
        playlists.add(id, ids(1, 2))

        database.libraryDao().setAvailable(ids(1), false)

        val songs = playlists.songs(id).first()
        assertEquals(ids(1, 2), songs.map { it.song.id })
        assertEquals(listOf(false, true), songs.map { it.song.available })
    }

    @Test
    fun playlistsAreCountedRenamedAndDeleted() = runBlocking {
        val second = create("Second")
        val first = create("First")
        playlists.add(second, ids(1, 2))

        assertEquals(listOf("First" to 0, "Second" to 2), playlists.playlists().first().map { it.name to it.songCount })

        playlists.rename(first, "Third")
        playlists.delete(second)

        assertEquals(listOf("Third"), playlists.playlists().first().map { it.name })
        assertNull(playlists.name(second).first())
        assertEquals(emptyList<String>(), songsOf(second))
    }

    @Test
    fun theNewestFavouriteComesFirst() = runBlocking {
        playlists.addFavourite(FavouriteEntity("local:1", addedAt = 10))
        playlists.addFavourite(FavouriteEntity("local:3", addedAt = 20))
        // Marking it again does not move it.
        playlists.addFavourite(FavouriteEntity("local:1", addedAt = 30))

        assertEquals(ids(3, 1), playlists.favourites().first().map { it.song.id })

        playlists.removeFavourite("local:3")
        assertEquals(ids(1), playlists.favouriteIds().first())
    }

    private fun save(current: Int, positionMs: Long, originals: List<Int>? = null) =
        queue.saveQueue(ids(1, 2, 3).map(::SongId), originals, current, positionMs)

    private val SavedQueue.ids get() = songs.map { it.id.value }

    @Test
    fun nothingSavedGivesAnEmptyQueue() = runBlocking {
        assertEquals(SavedQueue(), queue.load())
    }

    @Test
    fun theQueueComesBackAsItWas() = runBlocking {
        save(current = 1, positionMs = 500, originals = listOf(2, 0, 1))
        queue.saveModes(shuffle = true, repeat = RepeatMode.All)

        val saved = queue.load()

        assertEquals(ids(1, 2, 3), saved.ids)
        assertEquals(1, saved.current)
        assertEquals(500, saved.positionMs)
        assertEquals(listOf(2, 0, 1), saved.originalPositions)
        assertEquals(true, saved.shuffle)
        assertEquals(RepeatMode.All, saved.repeat)
    }

    @Test
    fun savingThePositionAlsoMovesToTheSong() = runBlocking {
        save(current = 0, positionMs = 500)

        queue.savePosition(current = 2, positionMs = 900)

        val saved = queue.load()
        assertEquals(2, saved.current)
        assertEquals(900, saved.positionMs)
        assertNull(saved.originalPositions)
    }

    @Test
    fun aMissingFileIsLeftOutOfTheQueue() = runBlocking {
        save(current = 1, positionMs = 500)

        database.libraryDao().setAvailable(ids(2), false)

        // The song after the missing one is up next, from its start.
        val saved = queue.load()
        assertEquals(ids(1, 3), saved.ids)
        assertEquals(1, saved.current)
        assertEquals(0, saved.positionMs)
    }
}
