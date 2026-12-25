package io.github.testertanim.pulsewave.ui.lyrics

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.data.LyricsRepository
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.playback.PlayerController
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** What the lyrics screen has to show for the song that is loaded. */
sealed interface LyricsPage {
    data object NothingPlaying : LyricsPage
    data object Loading : LyricsPage
    data object Missing : LyricsPage
    data object Failed : LyricsPage
    data class Shown(val lyrics: Lyrics) : LyricsPage
}

@HiltViewModel
class LyricsViewModel @Inject constructor(
    player: PlayerController,
    private val repository: LyricsRepository,
) : ViewModel() {

    private val attempt = MutableStateFlow(0)

    /** Follows the player from song to song. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val page: StateFlow<LyricsPage> = combine(
        player.state.map { it.current?.id }.distinctUntilChanged(),
        attempt,
    ) { id, _ -> id }
        .transformLatest { id ->
            if (id == null) {
                emit(LyricsPage.NothingPlaying)
                return@transformLatest
            }
            emit(LyricsPage.Loading)
            emit(
                try {
                    repository.lyrics(id)?.let(LyricsPage::Shown) ?: LyricsPage.Missing
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // Files and tags come from anywhere, and reading them can fail in many ways.
                    Log.e("PulseWave", "Could not read the lyrics", error)
                    LyricsPage.Failed
                },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsPage.Loading)

    fun retry() {
        attempt.value++
    }
}
