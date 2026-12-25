package io.github.testertanim.pulsewave.playback

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.first

/** Shared with SoundSettings: a file may have only one of these. */
internal val Context.playbackStore by preferencesDataStore(name = "playback")
private val SPEED = floatPreferencesKey("speed")

/** The choices about playback that outlive the service. */
internal class PlaybackPrefs(private val context: Context) {

    /** Normal speed if nothing was chosen, or the file cannot be read. */
    suspend fun speed(): Float = try {
        context.playbackStore.data.first()[SPEED] ?: 1f
    } catch (error: IOException) {
        Log.e("PulseWave", "Could not read the playback speed", error)
        1f
    }

    suspend fun setSpeed(speed: Float) {
        try {
            context.playbackStore.edit { it[SPEED] = speed }
        } catch (error: IOException) {
            Log.e("PulseWave", "Could not save the playback speed", error)
        }
    }
}
