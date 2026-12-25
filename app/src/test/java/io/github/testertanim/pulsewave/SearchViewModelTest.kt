package io.github.testertanim.pulsewave

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.search.SearchResults
import io.github.testertanim.pulsewave.ui.search.SearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private fun song(number: Int, title: String, artist: String) =
        Song(SongId("local:$number"), title, artist, null, 1000, "content://$number", null)

    private val library = FakeLibrary().apply {
        songs.value = listOf(song(1, "নদীর গান", "অরণ্য"), song(2, "Night Ferry", "The Lanterns"))
    }
    private val browse = FakeBrowse().apply {
        albums.value = listOf(Album("a", "Night Ferry", "The Lanterns", false, 2024, null, 1))
        artists.value = listOf(Artist("অরণ্য", "অরণ্য", 1), Artist("x", "The Lanterns", 1))
    }

    private val models = mutableListOf<SearchViewModel>()

    private fun model() = SearchViewModel(library, browse).also { models += it }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        stopAll(models)
        Dispatchers.resetMain()
    }

    private suspend fun ReceiveTurbine<Content<SearchResults>>.resultsFor(query: String): SearchResults {
        while (true) {
            val found = (awaitItem() as? Content.Ready)?.value
            if (found?.query == query) return found
        }
    }

    @Test
    fun `finds songs, albums and artists for what is typed`() = runTest {
        val viewModel = model()

        viewModel.results.test {
            viewModel.search("night")
            val english = resultsFor("night")
            assertEquals(listOf("Night Ferry"), english.songs.map { it.title })
            assertEquals(listOf("Night Ferry"), english.albums.map { it.title })
            assertEquals(emptyList<Artist>(), english.artists)

            viewModel.search("অরণ্য")
            val bangla = resultsFor("অরণ্য")
            assertEquals(listOf("নদীর গান"), bangla.songs.map { it.title })
            assertEquals(listOf("অরণ্য"), bangla.artists.map { it.name })
        }
    }

    @Test
    fun `follows the library while a search is open`() = runTest {
        val viewModel = model()

        viewModel.results.test {
            viewModel.search("ferry")
            assertEquals(1, resultsFor("ferry").songs.size)

            library.songs.value = emptyList()
            assertEquals(0, resultsFor("ferry").songs.size)
        }
    }
}
