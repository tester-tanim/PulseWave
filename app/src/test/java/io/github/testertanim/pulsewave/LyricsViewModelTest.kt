package io.github.testertanim.pulsewave

import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.LyricsRepository
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.lyrics.LyricsPage
import io.github.testertanim.pulsewave.ui.lyrics.LyricsViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModelTest {

    private class FakeLyrics : LyricsRepository {
        var find: (SongId) -> Lyrics? = { null }
        override suspend fun lyrics(id: SongId): Lyrics? {
            // Reading a file takes a while, during which the page says it is loading.
            delay(100)
            return find(id)
        }
    }

    private val player = FakePlayer()
    private val repository = FakeLyrics()
    private val models = mutableListOf<LyricsViewModel>()

    private fun model() = LyricsViewModel(player, repository).also { models += it }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        // The page goes on watching the player for a while, which must not outlast the test.
        stopAll(models)
        Dispatchers.resetMain()
    }

    private fun load(id: String) {
        player.state.value = PlayerState(
            current = CurrentSong(SongId.of("local", id), id, null, null),
        )
    }

    @Test
    fun thePageFollowsThePlayerFromSongToSong() = runTest {
        val words = Lyrics.Plain("words")
        repository.find = { id -> words.takeIf { id == SongId.of("local", "with") } }

        model().page.test {
            assertEquals(LyricsPage.NothingPlaying, awaitItem())
            load("with")
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Shown(words), awaitItem())
            load("without")
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Missing, awaitItem())
        }
    }

    @Test
    fun wordsThatCannotBeReadCanBeTriedAgain() = runTest {
        repository.find = { throw IOException("unreadable") }
        load("song")
        val model = model()

        model.page.test {
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Failed, awaitItem())
            repository.find = { Lyrics.Plain("back") }
            model.retry()
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Shown(Lyrics.Plain("back")), awaitItem())
        }
    }
}
