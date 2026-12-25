package io.github.testertanim.pulsewave.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Version
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.update.Release
import io.github.testertanim.pulsewave.update.UpdateFailure
import io.github.testertanim.pulsewave.update.UpdateProblem
import io.github.testertanim.pulsewave.update.Updater
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private const val DAY_MS = 24 * 60 * 60 * 1000L

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Downloaded(val release: Release, val file: File) : UpdateState

    /** [release] is there when it was the download that failed. */
    data class Failed(val problem: UpdateProblem, val release: Release?) : UpdateState
}

/** One for the whole app, so that a download goes on while other screens are open. */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updater: Updater,
    private val settings: AppSettings,
) : ViewModel() {

    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private val mutableFound = Channel<Version>(Channel.CONFLATED)

    /** A newer version that the app came across by itself. */
    val found: Flow<Version> = mutableFound.receiveAsFlow()

    init {
        viewModelScope.launch { lookByItself() }
    }

    fun check() {
        if (busy()) return
        mutableState.value = UpdateState.Checking
        viewModelScope.launch {
            mutableState.value = try {
                updater.newerRelease()?.let(UpdateState::Available) ?: UpdateState.UpToDate
            } catch (failure: UpdateFailure) {
                failed(failure, null)
            }
        }
    }

    fun download() {
        val release = when (val current = mutableState.value) {
            is UpdateState.Available -> current.release
            is UpdateState.Failed -> current.release
            else -> null
        } ?: return
        mutableState.value = UpdateState.Downloading(release, 0f)
        viewModelScope.launch {
            mutableState.value = try {
                val file = updater.download(release) {
                    mutableState.value = UpdateState.Downloading(release, it)
                }
                UpdateState.Downloaded(release, file)
            } catch (failure: UpdateFailure) {
                failed(failure, release)
            }
        }
    }

    private fun busy() = mutableState.value.let {
        it == UpdateState.Checking || it is UpdateState.Downloading
    }

    private fun failed(failure: UpdateFailure, release: Release?): UpdateState {
        Log.w("PulseWave", "Update failed: ${failure.problem}", failure)
        return UpdateState.Failed(failure.problem, release)
    }

    /** At most once a day, and only if the listener asked for it. Failures wait for tomorrow. */
    private suspend fun lookByItself() {
        try {
            if (!settings.checkForUpdates.first()) return
            val now = System.currentTimeMillis()
            // A clock set back would otherwise stop the checks.
            if (now - settings.lastUpdateCheckMs() in 0 until DAY_MS) return
            settings.setLastUpdateCheckMs(now)
            val release = updater.newerRelease() ?: return
            if (mutableState.value == UpdateState.Idle) {
                mutableState.value = UpdateState.Available(release)
                mutableFound.send(release.version)
            }
        } catch (failure: UpdateFailure) {
            Log.w("PulseWave", "The daily update check failed: ${failure.problem}", failure)
        } catch (error: IOException) {
            Log.w("PulseWave", "The daily update check could not read settings", error)
        }
    }
}
