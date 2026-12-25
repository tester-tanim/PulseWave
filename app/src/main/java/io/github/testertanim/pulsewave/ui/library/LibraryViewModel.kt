package io.github.testertanim.pulsewave.ui.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.data.MusicFolder
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LibraryState {
    data object Loading : LibraryState
    data class Ready(val songs: List<Song>, val scanFailed: Boolean = false) : LibraryState
    /** There is no music on the device. */
    data object Empty : LibraryState
    /** There is music, but every folder is switched off. */
    data object AllHidden : LibraryState
    data object Failed : LibraryState
}

private sealed interface Scan {
    data object Pending : Scan
    data class Done(val found: Int) : Scan
    data object Failed : Scan
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(private val library: LibraryRepository) : ViewModel() {

    private val scan = MutableStateFlow<Scan>(Scan.Pending)
    /** Counts up to read the saved library again after it failed. */
    private val attempt = MutableStateFlow(0)
    private var scanning: Job? = null

    val state: StateFlow<LibraryState> = attempt
        .flatMapLatest {
            combine(library.songs, library.folders, scan, ::stateOf).catch { error ->
                Log.e(TAG, "Could not read the saved library", error)
                emit(LibraryState.Failed)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState.Loading)

    /** Looks for new and changed files. Songs that are already shown stay meanwhile. */
    fun load() {
        if (scanning?.isActive == true) return
        if (state.value == LibraryState.Failed) attempt.value++
        if (scan.value == Scan.Failed) scan.value = Scan.Pending
        scanning = viewModelScope.launch {
            scan.value = try {
                Scan.Done(library.scan())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not scan for music", error)
                Scan.Failed
            }
        }
    }

    private fun stateOf(songs: List<Song>, folders: List<MusicFolder>, scan: Scan) = when {
        songs.isNotEmpty() -> LibraryState.Ready(songs, scanFailed = scan == Scan.Failed)
        scan == Scan.Failed -> LibraryState.Failed
        scan !is Scan.Done -> LibraryState.Loading
        scan.found == 0 -> LibraryState.Empty
        folders.isNotEmpty() && folders.none { it.included } -> LibraryState.AllHidden
        // The scan found files whose rows have not arrived yet.
        else -> LibraryState.Loading
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
