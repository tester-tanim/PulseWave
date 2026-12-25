package io.github.testertanim.pulsewave.ui.common

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Something a screen is waiting for. */
sealed interface Content<out T> {
    data object Loading : Content<Nothing>
    data class Ready<T>(val value: T) : Content<T>
    data object Failed : Content<Nothing>
}

/** Turns a repository's flow into a state for a screen, and can try it again. */
@OptIn(ExperimentalCoroutinesApi::class)
class Loader<T>(
    scope: CoroutineScope,
    /** Names the thing in the log if reading it fails. */
    private val what: String,
    source: () -> Flow<T>,
) {
    private val attempt = MutableStateFlow(0)

    val state: StateFlow<Content<T>> = attempt
        .flatMapLatest {
            source()
                .map<T, Content<T>> { Content.Ready(it) }
                .catch { error ->
                    Log.e("PulseWave", "Could not read $what", error)
                    emit(Content.Failed)
                }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), Content.Loading)

    fun retry() {
        attempt.value++
    }
}
