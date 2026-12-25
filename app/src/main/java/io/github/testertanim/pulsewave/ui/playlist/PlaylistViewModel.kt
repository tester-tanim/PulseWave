package io.github.testertanim.pulsewave.ui.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.ListedSong
import io.github.testertanim.pulsewave.data.PlaylistRepository
import io.github.testertanim.pulsewave.ui.common.Loader
import javax.inject.Inject
import kotlinx.coroutines.flow.map

/** What a playlist page, or the favourites page, shows. */
sealed interface PlaylistPage {
    /** [id] and [name] are null for the favourites. */
    data class Shown(val id: Long?, val name: String?, val songs: List<ListedSong>) : PlaylistPage

    /** The playlist has been deleted. */
    data object Gone : PlaylistPage
}

/** The argument of the route names the playlist; without one this is the favourites. */
@HiltViewModel
class PlaylistViewModel @Inject constructor(
    saved: SavedStateHandle,
    repository: PlaylistRepository,
) : ViewModel() {

    private val id: Long? = saved.get<String>("playlist")?.toLongOrNull()

    private val loader = Loader(viewModelScope, "this list") {
        if (id == null) {
            repository.favourites.map { PlaylistPage.Shown(null, null, it) }
        } else {
            repository.playlist(id).map { contents ->
                contents?.let { PlaylistPage.Shown(id, it.name, it.songs) } ?: PlaylistPage.Gone
            }
        }
    }

    val page = loader.state

    fun retry() = loader.retry()
}
