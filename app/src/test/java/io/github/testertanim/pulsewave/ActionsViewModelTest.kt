package io.github.testertanim.pulsewave

import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.ListedSong
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.PlaylistContents
import io.github.testertanim.pulsewave.data.PlaylistRepository
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.playback.QueueItem
import io.github.testertanim.pulsewave.ui.common.ActionMessage
import io.github.testertanim.pulsewave.ui.common.ActionsViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActionsViewModelTest {

    private class FakePlayer : PlayerController {
        val events = mutableListOf<String>()
        override val state = MutableStateFlow(PlayerState())
        override val queue = MutableStateFlow(emptyList<QueueItem>())
        override val problems = emptyFlow<PlaybackProblem>()
        override val positionMs = 0L
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun play(songs: List<Song>, startIndex: Int) = Unit
        override fun togglePlayPause() = Unit
        override fun next() = Unit
        override fun previous() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun playNext(songs: List<Song>) {
            events += "next ${songs.size}"
        }
        override fun addToQueue(songs: List<Song>) {
            events += "queue ${songs.size}"
        }
        override fun playFromQueue(key: Long) = Unit
        override fun moveInQueue(key: Long, toIndex: Int) = Unit
        override fun removeFromQueue(key: Long) = Unit
        override fun setShuffle(on: Boolean) = Unit
        override fun setRepeat(mode: RepeatMode) = Unit
    }

    private class FakePlaylists : PlaylistRepository {
        val held = mutableMapOf<Long, MutableSet<SongId>>()
        var broken = false
        override val playlists = MutableStateFlow(emptyList<Playlist>())
        override val favouriteIds = MutableStateFlow(emptySet<SongId>())
        override val favourites = flowOf(emptyList<ListedSong>())
        override fun playlist(id: Long): Flow<PlaylistContents?> = flowOf(null)
        override suspend fun create(name: String): Long {
            val id = held.size + 1L
            held[id] = mutableSetOf()
            return id
        }
        override suspend fun rename(id: Long, name: String) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun add(id: Long, songs: List<SongId>): Int {
            if (broken) throw IOException("disk full")
            val set = held.getOrPut(id) { mutableSetOf() }
            return songs.count(set::add)
        }
        override suspend fun remove(id: Long, song: SongId) = Unit
        override suspend fun reorder(id: Long, songs: List<SongId>) = Unit
        override suspend fun setFavourite(song: SongId, favourite: Boolean) {
            favouriteIds.value =
                if (favourite) favouriteIds.value + song else favouriteIds.value - song
        }
    }

    private val player = FakePlayer()
    private val repository = FakePlaylists()
    private val song = Song(SongId("local:1"), "One", null, null, 1000, "content://1", null)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `says whether the songs were new to the playlist`() = runTest {
        val viewModel = ActionsViewModel(player, repository)
        val playlist = Playlist(3, "Mine", 0)

        viewModel.messages.test {
            viewModel.addTo(playlist, listOf(song.id))
            assertEquals(ActionMessage.AddedTo("Mine"), awaitItem())
            viewModel.addTo(playlist, listOf(song.id))
            assertEquals(ActionMessage.AlreadyIn("Mine"), awaitItem())
        }
    }

    @Test
    fun `makes a playlist with the songs that were waiting for one`() = runTest {
        val viewModel = ActionsViewModel(player, repository)

        viewModel.messages.test {
            viewModel.create("New", listOf(song.id))
            assertEquals(ActionMessage.AddedTo("New"), awaitItem())
        }
        assertEquals(mapOf(1L to setOf(song.id)), repository.held)
    }

    @Test
    fun `says when a change could not be saved`() = runTest {
        repository.broken = true
        val viewModel = ActionsViewModel(player, repository)

        viewModel.messages.test {
            viewModel.addTo(Playlist(3, "Mine", 0), listOf(song.id))
            assertEquals(ActionMessage.SaveFailed, awaitItem())
        }
    }

    @Test
    fun `speaks of the queue only when something is already in it`() = runTest {
        val viewModel = ActionsViewModel(player, repository)

        viewModel.messages.test {
            // Nothing is loaded, so the song simply starts.
            viewModel.playNext(listOf(song))
            expectNoEvents()

            player.state.value = PlayerState(CurrentSong(song.id, "One", null, null))
            viewModel.playNext(listOf(song))
            assertEquals(ActionMessage.PlayingNext, awaitItem())
            viewModel.addToQueue(listOf(song))
            assertEquals(ActionMessage.AddedToQueue, awaitItem())
        }
        assertEquals(listOf("next 1", "next 1", "queue 1"), player.events)
    }
}
