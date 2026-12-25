package io.github.testertanim.pulsewave

import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.ui.library.LibraryState
import io.github.testertanim.pulsewave.ui.library.LibraryViewModel
import java.io.IOException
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
class LibraryViewModelTest {

    private class FakeSource(var result: () -> List<Song>) : MusicSource {
        override val name = "local"
        override suspend fun songs() = result()
    }

    private fun song(id: Int, title: String) =
        Song(SongId.of("local", "$id"), title, null, null, 1000, "content://$id", null)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `lists songs in title order, ignoring case`() = runTest {
        val source = FakeSource { listOf(song(1, "banana"), song(2, "Cherry"), song(3, "Apple")) }
        val viewModel = LibraryViewModel(LibraryRepository(source))

        viewModel.state.test {
            assertEquals(LibraryState.Loading, awaitItem())
            viewModel.load()
            val ready = awaitItem() as LibraryState.Ready
            assertEquals(listOf("Apple", "banana", "Cherry"), ready.songs.map { it.title })
        }
    }

    @Test
    fun `reports a source that cannot be read and recovers on retry`() = runTest {
        val source = FakeSource { throw IOException("broken") }
        val viewModel = LibraryViewModel(LibraryRepository(source))

        viewModel.state.test {
            assertEquals(LibraryState.Loading, awaitItem())
            viewModel.load()
            assertEquals(LibraryState.Failed, awaitItem())

            source.result = { emptyList() }
            viewModel.load()
            assertEquals(LibraryState.Loading, awaitItem())
            assertEquals(LibraryState.Ready(emptyList()), awaitItem())
        }
    }
}
