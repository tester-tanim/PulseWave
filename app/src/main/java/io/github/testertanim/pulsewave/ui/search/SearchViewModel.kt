package io.github.testertanim.pulsewave.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.SearchIndex
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.ui.common.Loader
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

data class SearchResults(
    val query: String,
    val songs: List<Song>,
    val albums: List<Album>,
    val artists: List<Artist>,
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

/** The library prepared for searching. Built when the library changes, not for each letter. */
private class Indexes(songs: List<Song>, albums: List<Album>, artists: List<Artist>) {
    private val songIndex = SearchIndex(songs, Song::title) { listOf(it.artist, it.album) }
    private val albumIndex = SearchIndex(albums, Album::title) { listOf(it.artist) }
    private val artistIndex = SearchIndex(artists, Artist::name)

    fun find(query: String) = SearchResults(
        query,
        songIndex.find(query),
        albumIndex.find(query),
        artistIndex.find(query),
    )
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    library: LibraryRepository,
    browse: BrowseRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    private val loader = Loader(viewModelScope, "the search results") {
        val indexes = combine(library.songs, browse.albums, browse.artists, ::Indexes)
            .flowOn(Dispatchers.Default)
        combine(indexes, query) { index, text -> index.find(text) }.flowOn(Dispatchers.Default)
    }

    val results = loader.state

    fun search(text: String) {
        query.value = text
    }

    fun retry() = loader.retry()
}
