package io.github.testertanim.pulsewave.core.database

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The order and the grouping of what the screens show. */
class BrowseQueriesTest {

    private lateinit var database: PulseWaveDatabase
    private lateinit var dao: LibraryDao

    @Before
    fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, PulseWaveDatabase::class.java).build()
        dao = database.libraryDao()
        runBlocking {
            dao.upsertAlbums(
                listOf(
                    AlbumEntity("x", "Xylophone", null, 1990, null),
                    AlbumEntity("m", "Mixed", null, null, null),
                    AlbumEntity("v", "Vault", "Collector", 2020, null),
                ),
            )
            dao.addArtists(listOf("ann", "bob").map { ArtistEntity(it, it.replaceFirstChar(Char::uppercase), null) })
            dao.upsertSongs(
                listOf(
                    song("1", "Delta", "Ann", "x", track = 2, added = 10, duration = 300),
                    song("2", "Alpha", "Ann", "x", track = 1, added = 40, duration = 100),
                    song("3", "Charlie", "Bob", "m", track = 1, added = 30, duration = 200),
                    song("4", "Bravo", "Ann, Bob", "m", track = 2, added = 20, duration = 400),
                    song("5", "Echo", null, "v", track = 1, added = 50, duration = 500),
                ),
            )
            dao.addSongArtists(
                listOf(
                    SongArtistEntity("1", "ann", 0),
                    SongArtistEntity("2", "ann", 0),
                    SongArtistEntity("3", "bob", 0),
                    SongArtistEntity("4", "ann", 0),
                    SongArtistEntity("4", "bob", 1),
                ),
            )
        }
    }

    @After
    fun close() = database.close()

    private fun song(
        id: String,
        title: String,
        artist: String?,
        album: String,
        track: Int,
        added: Long,
        duration: Long,
    ) = SongEntity(
        id = id, source = "local", sourceId = id, stamp = "v", title = title, artist = artist,
        albumId = album, genre = "Pop", trackNo = track, discNo = null, durationMs = duration,
        uri = "content://$id", coverUri = null, format = null, dateAdded = added,
        available = true, folder = if (id == "5") "/other" else "/music", fileName = "$id.mp3",
        sizeBytes = 1,
    )

    private fun titles(sort: String, hidden: List<String> = emptyList()) = runBlocking {
        dao.songs(hidden, sort).first().map { it.song.title }
    }

    @Test
    fun songsCanBeOrderedInFiveWays() {
        assertEquals(listOf("Alpha", "Bravo", "Charlie", "Delta", "Echo"), titles("Title"))
        // By artist, then title; songs without one come last.
        assertEquals(listOf("Alpha", "Delta", "Bravo", "Charlie", "Echo"), titles("Artist"))
        // Album by album, in track order.
        assertEquals(listOf("Charlie", "Bravo", "Echo", "Alpha", "Delta"), titles("Album"))
        assertEquals(listOf("Echo", "Alpha", "Charlie", "Bravo", "Delta"), titles("DateAdded"))
        assertEquals(listOf("Alpha", "Charlie", "Delta", "Bravo", "Echo"), titles("Duration"))
    }

    @Test
    fun aSongsFileIsKnownWhileItIsThere() = runBlocking {
        assertEquals(SongFileRow("content://5", "/other", "5.mp3"), dao.fileOf("5"))
        assertNull(dao.fileOf("missing"))

        database.openHelper.writableDatabase.execSQL("UPDATE song SET available = 0 WHERE id = '5'")

        assertNull(dao.fileOf("5"))
    }

    @Test
    fun albumsKnowTheirArtist() = runBlocking {
        val albums = dao.albums(emptyList(), "Title").first().associateBy { it.album.id }

        assertEquals("Ann", albums.getValue("x").shownArtist)
        // Two different artists lead its songs.
        assertNull(albums.getValue("m").shownArtist)
        assertEquals(2, albums.getValue("m").artistCount)
        // The album's own artist tag wins.
        assertEquals("Collector", albums.getValue("v").shownArtist)
    }

    @Test
    fun albumsCanBeOrdered() = runBlocking {
        suspend fun order(sort: String) = dao.albums(emptyList(), sort).first().map { it.album.id }

        assertEquals(listOf("m", "v", "x"), order("Title"))
        assertEquals(listOf("x", "v", "m"), order("Artist"))
        // Newest first; an unknown year goes last.
        assertEquals(listOf("v", "x", "m"), order("Year"))
        assertEquals(listOf("v", "x", "m"), order("DateAdded"))
    }

    @Test
    fun anArtistPageHasTheirSongsAndAlbums() = runBlocking {
        assertEquals("Bob", dao.artistName("bob").first())
        assertEquals(listOf("3", "4"), dao.artistSongs("bob", emptyList()).first().map { it.song.id })

        val album = dao.artistAlbums("bob", emptyList()).first().single()
        assertEquals("m", album.album.id)
        // The whole album is counted, not only this artist's part of it.
        assertEquals(2, album.songCount)
    }

    @Test
    fun hiddenFoldersAreLeftOutEverywhere() = runBlocking {
        val hidden = listOf("/other")

        assertNull(dao.album("v", hidden).first())
        assertEquals(listOf("m", "x"), dao.albums(hidden, "Title").first().map { it.album.id })
        assertEquals(4, dao.genreSongs("Pop", hidden).first().size)
        assertEquals("Alpha", dao.recentlyAdded(hidden, 1).first().single().song.title)
    }

    @Test
    fun historyGivesTheRecentAndTheFavourite() = runBlocking {
        dao.recordPlay(PlayEntity("1", playedAt = 100, listenedMs = 5))
        dao.recordPlay(PlayEntity("1", playedAt = 200, listenedMs = 5))
        dao.recordPlay(PlayEntity("2", playedAt = 300, listenedMs = 5))
        // The same play saved again, now longer: still one play.
        dao.recordPlay(PlayEntity("2", playedAt = 300, listenedMs = 9))
        // A song that is not in the library is passed over.
        dao.recordPlay(PlayEntity("gone", playedAt = 400, listenedMs = 5))

        assertEquals(listOf("2", "1"), dao.recentlyPlayed(emptyList(), 10).first().map { it.song.id })
        assertEquals(listOf("1", "2"), dao.mostPlayed(emptyList(), 10).first().map { it.song.id })
    }
}
