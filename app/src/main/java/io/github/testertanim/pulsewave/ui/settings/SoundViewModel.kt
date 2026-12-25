package io.github.testertanim.pulsewave.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.Sound
import io.github.testertanim.pulsewave.playback.SoundSettings
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class SoundViewModel @Inject constructor(private val settings: SoundSettings) : ViewModel() {

    private val mutableSound = MutableStateFlow<Sound?>(null)

    /** Null until the saved choices have been read. */
    val sound: StateFlow<Sound?> = mutableSound.asStateFlow()

    /** Only the newest matters: a moving slider makes more of them than can be saved. */
    private val unsaved = Channel<Sound>(Channel.CONFLATED)
    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** A choice could not be saved. */
    val saveFailed = failures.receiveAsFlow()

    init {
        viewModelScope.launch {
            mutableSound.value = settings.sound.first()
            for (sound in unsaved) save(sound)
        }
    }

    /** Can be heard at once. */
    fun change(sound: Sound) {
        mutableSound.value = sound
        unsaved.trySend(sound)
    }

    private suspend fun save(sound: Sound) {
        try {
            withContext(NonCancellable) { settings.set(sound) }
        } catch (error: IOException) {
            Log.e("PulseWave", "Could not save the sound settings", error)
            mutableSound.value = settings.sound.first()
            failures.send(Unit)
        }
    }
}
