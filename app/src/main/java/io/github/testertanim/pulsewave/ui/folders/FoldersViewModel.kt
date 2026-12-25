package io.github.testertanim.pulsewave.ui.folders

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.data.MusicFolder
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FoldersState {
    data object Loading : FoldersState
    data class Ready(val folders: List<MusicFolder>) : FoldersState
    data object Failed : FoldersState
}

@HiltViewModel
class FoldersViewModel @Inject constructor(private val library: LibraryRepository) : ViewModel() {

    val state: StateFlow<FoldersState> = library.folders
        .map<List<MusicFolder>, FoldersState> { FoldersState.Ready(it) }
        .catch { error ->
            Log.e(TAG, "Could not read the folders", error)
            emit(FoldersState.Failed)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FoldersState.Loading)

    private val mutableSaveFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveFailed: Flow<Unit> = mutableSaveFailed.asSharedFlow()

    fun setIncluded(path: String, included: Boolean) {
        viewModelScope.launch {
            try {
                library.setFolderIncluded(path, included)
            } catch (error: IOException) {
                Log.e(TAG, "Could not save the folder choice", error)
                mutableSaveFailed.emit(Unit)
            }
        }
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
