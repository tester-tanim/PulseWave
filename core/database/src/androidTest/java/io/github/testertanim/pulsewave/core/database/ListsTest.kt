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
