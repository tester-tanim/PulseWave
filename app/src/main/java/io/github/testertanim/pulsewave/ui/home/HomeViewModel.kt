package io.github.testertanim.pulsewave.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.ui.common.Loader
import javax.inject.Inject
import kotlinx.coroutines.flow.combine

data class HomeSections(
    val recentlyPlayed: List<Song>,
    val recentlyAdded: List<Song>,
    val mostPlayed: List<Song>,
)

@HiltViewModel
class HomeViewModel @Inject constructor(browse: BrowseRepository) : ViewModel() {

    private val loader = Loader(viewModelScope, "the home screen") {
        combine(browse.recentlyPlayed, browse.recentlyAdded, browse.mostPlayed, ::HomeSections)
    }

    val sections = loader.state

    fun retry() = loader.retry()
}
