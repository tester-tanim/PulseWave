package io.github.testertanim.pulsewave.ui.lyrics

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.LyricsQuery
import io.github.testertanim.pulsewave.data.LyricsRepository
import io.github.testertanim.pulsewave.lyrics.OnlineFailure
import io.github.testertanim.pulsewave.lyrics.OnlineLyrics
import io.github.testertanim.pulsewave.lyrics.OnlineProblem
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface SearchStage {
    data object Searching : SearchStage

    /** Empty when nothing matches. */
    data class Results(val lyrics: List<OnlineLyrics>) : SearchStage
    data class Failed(val problem: OnlineProblem) : SearchStage

    /** There is no title to search for yet. */
    data object Waiting : SearchStage
}

@HiltViewModel
class LyricsSearchViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: LyricsRepository,
) : ViewModel() {

    private val song = SongId(checkNotNull(saved.get<String>("song")))

    private val mutableQuery = MutableStateFlow(LyricsQuery("", ""))

    /** What the two fields hold. */
    val query: StateFlow<LyricsQuery> = mutableQuery.asStateFlow()

    private val mutableStage = MutableStateFlow<SearchStage>(SearchStage.Searching)
    val stage: StateFlow<SearchStage> = mutableStage.asStateFlow()

    private val outcomes = Channel<Boolean>(Channel.BUFFERED)

    /** Whether the chosen lyrics could be saved. */
    val chosen = outcomes.receiveAsFlow()

    private var search: Job? = null

    init {
        // Opening the page is asking for a search, so the first one starts by itself.
        viewModelScope.launch {
            try {
                mutableQuery.value = repository.queryFor(song)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not read the song to search for", error)
            }
            search()
        }
    }

    fun edit(query: LyricsQuery) {
        mutableQuery.value = query
    }

    fun search() {
        search?.cancel()
        val wanted = mutableQuery.value
        if (wanted.title.isBlank()) {
            mutableStage.value = SearchStage.Waiting
            return
        }
        mutableStage.value = SearchStage.Searching
        search = viewModelScope.launch {
            mutableStage.value = try {
                SearchStage.Results(repository.search(song, wanted))
            } catch (error: OnlineFailure) {
                Log.w(TAG, "The lyrics search failed", error)
                SearchStage.Failed(error.problem)
            }
        }
    }

    fun choose(lyrics: OnlineLyrics) {
        viewModelScope.launch {
            val saved = try {
                repository.save(song, lyrics)
                true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not save the lyrics", error)
                false
            }
            outcomes.send(saved)
        }
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
