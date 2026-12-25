package io.github.testertanim.pulsewave.ui.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LibraryState {
    data object Loading : LibraryState
    data class Ready(val songs: List<Song>) : LibraryState
    data object Failed : LibraryState
}

class LibraryViewModel(private val library: LibraryRepository) : ViewModel() {

    private val mutableState = MutableStateFlow<LibraryState>(LibraryState.Loading)
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    private var loading: Job? = null

    /** Reads the songs again. A list that is already shown stays until the new one is ready. */
    fun load() {
        if (loading?.isActive == true) return
        if (mutableState.value == LibraryState.Failed) mutableState.value = LibraryState.Loading
        loading = viewModelScope.launch {
            mutableState.value = try {
                LibraryState.Ready(library.songs())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PulseWave", "Could not read the music library", error)
                LibraryState.Failed
            }
        }
    }
}
