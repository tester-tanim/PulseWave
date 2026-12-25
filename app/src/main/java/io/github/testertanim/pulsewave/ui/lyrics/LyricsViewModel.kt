package io.github.testertanim.pulsewave.ui.lyrics

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.LyricsAnswer
import io.github.testertanim.pulsewave.data.LyricsRepository
import io.github.testertanim.pulsewave.data.LyricsStyle
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.lyrics.OnlineProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** What the lyrics screen has to show for the song that is loaded. */
sealed interface LyricsPage {
    data object NothingPlaying : LyricsPage
    data object Loading : LyricsPage

    /** [problem] says why looking online gave nothing, if that failed. */
    data class Missing(val song: SongId, val problem: OnlineProblem? = null) : LyricsPage
    data object Failed : LyricsPage
    data class Shown(
        val song: SongId,
        val lyrics: Lyrics,
        /** How much sooner than written the lines are shown. Negative is later. */
        val offsetMs: Long = 0,
        /** True for a copy from the internet, which can be removed. */
        val saved: Boolean = false,
    ) : LyricsPage
}

@HiltViewModel
class LyricsViewModel @Inject constructor(
    player: PlayerController,
    private val repository: LyricsRepository,
    private val settings: AppSettings,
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
            emitAll(
                repository.lyrics(id)
                    .map<LyricsAnswer, LyricsPage> { answer ->
                        when (answer) {
                            is LyricsAnswer.Found ->
                                LyricsPage.Shown(id, answer.lyrics, answer.offsetMs, answer.saved)
                            is LyricsAnswer.Missing -> LyricsPage.Missing(id, answer.problem)
                        }
                    }
                    .catch { error ->
                        // Files and tags come from anywhere, and can fail in many ways.
                        Log.e("PulseWave", "Could not read the lyrics", error)
                        emit(LyricsPage.Failed)
                    },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsPage.Loading)

    val style: StateFlow<LyricsStyle> = settings.lyricsStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsStyle.List)

    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** A change could not be saved. */
    val saveFailed = failures.receiveAsFlow()

    fun retry() {
        attempt.value++
    }

    fun setStyle(style: LyricsStyle) = change { settings.setLyricsStyle(style) }

    fun setOffset(song: SongId, offsetMs: Long) = change { repository.setOffset(song, offsetMs) }

    fun removeSaved(song: SongId) = change { repository.removeSaved(song) }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PulseWave", "Could not save a change to the lyrics", error)
                failures.send(Unit)
            }
        }
    }
}
