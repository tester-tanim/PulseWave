package io.github.testertanim.pulsewave.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.ThemeChoice
import io.github.testertanim.pulsewave.scrobble.ScrobbleRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: AppSettings,
    scrobbles: ScrobbleRepository,
) : ViewModel() {

    /** False in a build that was made without the keys for it. */
    val offersLastFm = scrobbles.available

    val appearance = settings.appearance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Appearance())
    val checkForUpdates = settings.checkForUpdates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val onlineLyrics = settings.onlineLyrics
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val androidAuto = settings.androidAuto
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** A choice could not be saved. */
    val saveFailed = failures.receiveAsFlow()

    fun setTheme(theme: ThemeChoice) = save { settings.setTheme(theme) }

    fun setWallpaperColours(on: Boolean) = save { settings.setWallpaperColours(on) }

    fun setCheckForUpdates(on: Boolean) = save { settings.setCheckForUpdates(on) }

    fun setOnlineLyrics(on: Boolean) = save { settings.setOnlineLyrics(on) }

    fun setAndroidAuto(on: Boolean) = save { settings.setAndroidAuto(on) }

    private fun save(write: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                write()
            } catch (error: IOException) {
                Log.e("PulseWave", "Could not save a setting", error)
                failures.send(Unit)
            }
        }
    }
}
