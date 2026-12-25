package io.github.testertanim.pulsewave.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.AlbumContents
import io.github.testertanim.pulsewave.data.ArtistContents
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.ui.common.Loader
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What an album, artist or genre page shows. */
sealed interface CollectionPage {
    data class OfAlbum(val contents: AlbumContents) : CollectionPage
    data class OfArtist(val contents: ArtistContents) : CollectionPage
    data class OfGenre(val name: String, val songs: List<Song>) : CollectionPage

    /** Its files were removed or their folders switched off. */
    data object Gone : CollectionPage
}

/** The argument of the route says which page this is. */
@HiltViewModel
class CollectionViewModel @Inject constructor(
    saved: SavedStateHandle,
    browse: BrowseRepository,
) : ViewModel() {

    private val album: String? = saved["album"]
    private val artist: String? = saved["artist"]
    private val genre: String? = saved["genre"]

    private val loader = Loader(viewModelScope, "these songs") { pages(browse) }

    val page = loader.state

    fun retry() = loader.retry()

    private fun pages(browse: BrowseRepository): Flow<CollectionPage> = when {
        album != null -> browse.album(album).map { contents ->
            contents?.let(CollectionPage::OfAlbum) ?: CollectionPage.Gone
        }
        artist != null -> browse.artist(artist).map { contents ->
            contents?.let(CollectionPage::OfArtist) ?: CollectionPage.Gone
        }
        else -> {
            val name = checkNotNull(genre) { "The route names no page" }
            browse.genre(name).map { songs ->
                if (songs.isEmpty()) CollectionPage.Gone else CollectionPage.OfGenre(name, songs)
            }
        }
    }
}
