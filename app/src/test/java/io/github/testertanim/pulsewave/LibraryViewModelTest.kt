package io.github.testertanim.pulsewave

import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.data.MusicFolder
import io.github.testertanim.pulsewave.ui.library.LibraryState
import io.github.testertanim.pulsewave.ui.library.LibraryViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

    private class FakeLibrary : LibraryRepository {
        override val songs = MutableStateFlow(emptyList<Song>())
        override val folders = MutableStateFlow(emptyList<MusicFolder>())
        var onScan: () -> Int = { 0 }
        override suspend fun scan() = onScan()
        override suspend fun setFolderIncluded(path: String, included: Boolean) = Unit
    }

    private val song =
        Song(SongId("local:1"), "Song", null, null, 1000, "content://1", null)
    private val library = FakeLibrary()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `shows songs once the first scan has found them`() = runTest {
        library.onScan = {
            library.songs.value = listOf(song)
            1
        }
        val viewModel = LibraryViewModel(library)

        viewModel.state.test {
            assertEquals(LibraryState.Loading, awaitItem())
            viewModel.load()
            assertEquals(listOf(song), (expectMostRecentItem() as LibraryState.Ready).songs)
        }
    }

    @Test
    fun `tells an empty device apart from switched-off folders`() = runTest {
        val viewModel = LibraryViewModel(library)

        viewModel.state.test {
            viewModel.load()
            assertEquals(LibraryState.Empty, expectMostRecentItem())

            library.folders.value = listOf(MusicFolder("/music", 3, included = false))
            library.onScan = { 3 }
            viewModel.load()
            assertEquals(LibraryState.AllHidden, expectMostRecentItem())
        }
    }

    @Test
    fun `a failed first scan can be retried`() = runTest {
        library.onScan = { throw IOException("broken") }
        val viewModel = LibraryViewModel(library)

        viewModel.state.test {
            viewModel.load()
            assertEquals(LibraryState.Failed, expectMostRecentItem())

            library.onScan = { 0 }
            viewModel.load()
            assertEquals(LibraryState.Empty, expectMostRecentItem())
        }
    }

    @Test
    fun `a failed rescan keeps the songs and says so`() = runTest {
        library.songs.value = listOf(song)
        library.onScan = { throw IOException("broken") }
        val viewModel = LibraryViewModel(library)

        viewModel.state.test {
            viewModel.load()
            assertEquals(
                LibraryState.Ready(listOf(song), scanFailed = true),
                expectMostRecentItem(),
            )
        }
    }
}
