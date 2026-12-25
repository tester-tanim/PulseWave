package io.github.testertanim.pulsewave.ui.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.ui.common.Loader
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The albums, artists and genres tabs, and the order of every tab. */
@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val library: LibraryRepository,
    browse: BrowseRepository,
) : ViewModel() {

    private val albumList = Loader(viewModelScope, "the albums") { browse.albums }
    private val artistList = Loader(viewModelScope, "the artists") { browse.artists }
    private val genreList = Loader(viewModelScope, "the genres") { browse.genres }

    val albums = albumList.state
    val artists = artistList.state
    val genres = genreList.state

    val sorting: StateFlow<LibrarySorting> = library.sorting
        .catch { error ->
            Log.e(TAG, "Could not read the sort order", error)
            emit(LibrarySorting())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibrarySorting())

    private val mutableSaveFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveFailed: Flow<Unit> = mutableSaveFailed.asSharedFlow()

    fun sort(sorting: LibrarySorting) {
        viewModelScope.launch {
            try {
                library.setSorting(sorting)
            } catch (error: IOException) {
                Log.e(TAG, "Could not save the sort order", error)
                mutableSaveFailed.emit(Unit)
            }
        }
    }

    fun retry() {
        albumList.retry()
        artistList.retry()
        genreList.retry()
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
