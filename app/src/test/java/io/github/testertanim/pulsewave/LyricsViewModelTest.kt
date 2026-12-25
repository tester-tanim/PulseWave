package io.github.testertanim.pulsewave

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.LyricsAnswer
import io.github.testertanim.pulsewave.data.LyricsQuery
import io.github.testertanim.pulsewave.data.LyricsRepository
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.lyrics.OnlineFailure
import io.github.testertanim.pulsewave.lyrics.OnlineLyrics
import io.github.testertanim.pulsewave.lyrics.OnlineProblem
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.lyrics.LyricsPage
import io.github.testertanim.pulsewave.ui.lyrics.LyricsSearchViewModel
import io.github.testertanim.pulsewave.ui.lyrics.LyricsViewModel
import io.github.testertanim.pulsewave.ui.lyrics.SearchStage
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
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
        var find: (SongId) -> LyricsAnswer = { LyricsAnswer.Missing() }
        var results: () -> List<OnlineLyrics> = { emptyList() }
        val searched = mutableListOf<LyricsQuery>()
        val saved = mutableListOf<Pair<SongId, OnlineLyrics>>()
        private val offset = MutableStateFlow(0L)

        override fun lyrics(id: SongId): Flow<LyricsAnswer> = flow {
            // Reading a file takes a while, during which the page says it is loading.
            delay(100)
            val answer = find(id)
            emitAll(
                offset.map { if (answer is LyricsAnswer.Found) answer.copy(offsetMs = it) else answer },
            )
        }

        override suspend fun queryFor(id: SongId) = LyricsQuery("Title of ${id.sourceId}", "Artist")
        override suspend fun search(id: SongId, query: LyricsQuery): List<OnlineLyrics> {
            searched += query
            return results()
        }
        override suspend fun save(id: SongId, lyrics: OnlineLyrics) {
            saved += id to lyrics
        }
        override suspend fun setOffset(id: SongId, offsetMs: Long) {
            offset.value = offsetMs
        }
        override suspend fun removeSaved(id: SongId) = Unit
    }

    private val player = FakePlayer()
    private val repository = FakeLyrics()
    private val models = mutableListOf<ViewModel>()

    private fun model() = LyricsViewModel(player, repository, FakeSettings()).also { models += it }

    private fun searchModel() =
        LyricsSearchViewModel(SavedStateHandle(mapOf("song" to "local:5")), repository)
            .also { models += it }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        // The page goes on watching the player for a while, which must not outlast the test.
        stopAll(models)
        Dispatchers.resetMain()
    }

    private fun id(name: String) = SongId.of("local", name)

    private fun load(name: String) {
        player.state.value = PlayerState(current = CurrentSong(id(name), name, null, null))
    }

    @Test
    fun thePageFollowsThePlayerFromSongToSong() = runTest {
        val words = Lyrics.Plain("words")
        repository.find = {
            if (it == id("with")) LyricsAnswer.Found(words) else LyricsAnswer.Missing()
        }

        model().page.test {
            assertEquals(LyricsPage.NothingPlaying, awaitItem())
            load("with")
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Shown(id("with"), words), awaitItem())
            load("without")
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Missing(id("without")), awaitItem())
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
            repository.find = { LyricsAnswer.Found(Lyrics.Plain("back")) }
            model.retry()
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Shown(id("song"), Lyrics.Plain("back")), awaitItem())
        }
    }

    @Test
    fun aNewTimingShowsWithoutLoadingAgain() = runTest {
        val words = Lyrics.Plain("words")
        repository.find = { LyricsAnswer.Found(words, saved = true) }
        load("song")
        val model = model()

        model.page.test {
            assertEquals(LyricsPage.Loading, awaitItem())
            assertEquals(LyricsPage.Shown(id("song"), words, saved = true), awaitItem())
            model.setOffset(id("song"), -250)
            assertEquals(LyricsPage.Shown(id("song"), words, -250, saved = true), awaitItem())
        }
    }

    @Test
    fun searchingStartsWithTheSongAndSavesTheChoice() = runTest {
        val found = OnlineLyrics(1, "T", "A", null, 1_000, null, "words")
        repository.results = { listOf(found) }
        val model = searchModel()

        assertEquals(LyricsQuery("Title of 5", "Artist"), repository.searched.single())
        assertEquals(SearchStage.Results(listOf(found)), model.stage.value)
        model.chosen.test {
            model.choose(found)
            assertEquals(true, awaitItem())
        }
        assertEquals(listOf(SongId("local:5") to found), repository.saved.toList())
    }

    @Test
    fun aFailedSearchCanBeRepeated() = runTest {
        repository.results = { throw OnlineFailure(OnlineProblem.Network, "offline") }
        val model = searchModel()
        assertEquals(SearchStage.Failed(OnlineProblem.Network), model.stage.value)

        repository.results = { emptyList() }
        model.edit(LyricsQuery("Other", ""))
        model.search()
        assertEquals(SearchStage.Results(emptyList()), model.stage.value)
        assertEquals("Other", repository.searched.last().title)

        model.edit(LyricsQuery(" ", ""))
        model.search()
        assertEquals(SearchStage.Waiting, model.stage.value)
    }
}
