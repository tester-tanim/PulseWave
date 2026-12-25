package io.github.testertanim.pulsewave.ui.common

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.PlaylistRepository
import io.github.testertanim.pulsewave.playback.PlayerController
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What to tell the listener after they have done something. */
sealed interface ActionMessage {
    data object PlayingNext : ActionMessage
    data object AddedToQueue : ActionMessage
    data class AddedTo(val playlist: String) : ActionMessage
    data class AlreadyIn(val playlist: String) : ActionMessage
    data object SaveFailed : ActionMessage
}

/** What can be done with songs and playlists from any screen. */
@HiltViewModel
class ActionsViewModel @Inject constructor(
    private val player: PlayerController,
    private val repository: PlaylistRepository,
) : ViewModel() {

    val playlists: StateFlow<List<Playlist>> = repository.playlists.kept(emptyList(), "playlists")

    val favourites: StateFlow<Set<SongId>> = repository.favouriteIds.kept(emptySet(), "favourites")

    private val mutableMessages = MutableSharedFlow<ActionMessage>(extraBufferCapacity = 4)
    val messages: Flow<ActionMessage> = mutableMessages.asSharedFlow()

    fun playNext(songs: List<Song>) {
        // With nothing loaded the songs start at once, which needs no words.
        if (player.state.value.current != null) mutableMessages.tryEmit(ActionMessage.PlayingNext)
        player.playNext(songs)
    }

    fun addToQueue(songs: List<Song>) {
        if (player.state.value.current != null) mutableMessages.tryEmit(ActionMessage.AddedToQueue)
        player.addToQueue(songs)
    }

    fun setFavourite(song: SongId, favourite: Boolean) = change {
        repository.setFavourite(song, favourite)
    }

    fun addTo(playlist: Playlist, songs: List<SongId>) = change {
        val added = repository.add(playlist.id, songs)
        mutableMessages.emit(
            if (added > 0) {
                ActionMessage.AddedTo(playlist.name)
            } else {
                ActionMessage.AlreadyIn(playlist.name)
            },
        )
    }

    /** Makes a playlist, and puts [songs] in it if there are any. */
    fun create(name: String, songs: List<SongId> = emptyList()) = change {
        val id = repository.create(name)
        if (songs.isNotEmpty()) {
            repository.add(id, songs)
            mutableMessages.emit(ActionMessage.AddedTo(name))
        }
    }

    fun rename(playlist: Long, name: String) = change { repository.rename(playlist, name) }

    fun delete(playlist: Long) = change { repository.delete(playlist) }

    fun remove(playlist: Long, song: SongId) = change { repository.remove(playlist, song) }

    fun reorder(playlist: Long, songs: List<SongId>) = change {
        repository.reorder(playlist, songs)
    }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not save a change to the lists", error)
                mutableMessages.emit(ActionMessage.SaveFailed)
            }
        }
    }

    private fun <T> Flow<T>.kept(initial: T, what: String): StateFlow<T> =
        catch { error ->
            Log.e(TAG, "Could not read the $what", error)
            emit(initial)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    private companion object {
        const val TAG = "PulseWave"
    }
}
