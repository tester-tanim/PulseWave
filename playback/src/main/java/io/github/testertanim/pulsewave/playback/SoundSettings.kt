package io.github.testertanim.pulsewave.playback

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.testertanim.pulsewave.core.model.ReplayGainMode
import io.github.testertanim.pulsewave.core.model.Sound
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val EQUALISER_ON = booleanPreferencesKey("equaliser_on")
private val BANDS = stringPreferencesKey("equaliser_bands")
private val BASS_BOOST = floatPreferencesKey("bass_boost")
private val REPLAY_GAIN = stringPreferencesKey("replay_gain")
private val CROSSFADE = intPreferencesKey("crossfade_seconds")

/** The listener's choices about the sound. The playback service follows them as they change. */
interface SoundSettings {
    val sound: Flow<Sound>

    /** Throws an IOException if the choices cannot be saved. */
    suspend fun set(sound: Sound)
}

@Singleton
class StoredSoundSettings @Inject constructor(
    @ApplicationContext private val context: Context,
) : SoundSettings {

    override val sound: Flow<Sound> = context.playbackStore.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.e("PulseWave", "Could not read the sound settings", error)
            emit(emptyPreferences())
        }
        .map(::read)
        .distinctUntilChanged()

    override suspend fun set(sound: Sound) {
        val allowed = sound.withinLimits()
        context.playbackStore.edit {
            it[EQUALISER_ON] = allowed.equaliserOn
            it[BANDS] = allowed.bands.joinToString(",")
            it[BASS_BOOST] = allowed.bassBoost
            it[REPLAY_GAIN] = allowed.replayGain.name
            it[CROSSFADE] = allowed.crossfadeSeconds
        }
    }

    private fun read(stored: Preferences) = Sound(
        equaliserOn = stored[EQUALISER_ON] ?: false,
        bands = stored[BANDS].orEmpty().split(',').map { it.toFloatOrNull() ?: 0f },
        bassBoost = stored[BASS_BOOST] ?: 0f,
        replayGain = ReplayGainMode.entries.find { it.name == stored[REPLAY_GAIN] }
            ?: ReplayGainMode.Off,
        crossfadeSeconds = stored[CROSSFADE] ?: 0,
    ).withinLimits()
}
