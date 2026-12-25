package io.github.testertanim.pulsewave.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val THEME = stringPreferencesKey("theme")
private val WALLPAPER_COLOURS = booleanPreferencesKey("wallpaper_colours")
private val CHECK_FOR_UPDATES = booleanPreferencesKey("check_for_updates")
private val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")

enum class ThemeChoice { System, Light, Dark }

/** How the app looks. */
data class Appearance(
    val theme: ThemeChoice = ThemeChoice.System,
    /** Colours taken from the wallpaper, on Android 12 and later. */
    val wallpaperColours: Boolean = true,
)

/** The listener's choices about the app itself. */
interface AppSettings {
    val appearance: Flow<Appearance>

    /** Off unless switched on: the app stays offline until asked. */
    val checkForUpdates: Flow<Boolean>

    suspend fun setTheme(theme: ThemeChoice)
    suspend fun setWallpaperColours(on: Boolean)
    suspend fun setCheckForUpdates(on: Boolean)

    /** When the app last looked for an update by itself, or 0. */
    suspend fun lastUpdateCheckMs(): Long
    suspend fun setLastUpdateCheckMs(time: Long)
}

@Singleton
class StoredAppSettings @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppSettings {

    /** An unreadable file counts as an empty one, so the app still starts. */
    private val stored = context.settingsStore.data.catch { error ->
        if (error !is IOException) throw error
        Log.e("PulseWave", "Could not read the settings", error)
        emit(emptyPreferences())
    }

    override val appearance: Flow<Appearance> = stored
        .map {
            Appearance(
                theme = ThemeChoice.entries.find { theme -> theme.name == it[THEME] }
                    ?: ThemeChoice.System,
                wallpaperColours = it[WALLPAPER_COLOURS] ?: true,
            )
        }
        .distinctUntilChanged()

    override val checkForUpdates: Flow<Boolean> = stored
        .map { it[CHECK_FOR_UPDATES] ?: false }
        .distinctUntilChanged()

    override suspend fun setTheme(theme: ThemeChoice) {
        context.settingsStore.edit { it[THEME] = theme.name }
    }

    override suspend fun setWallpaperColours(on: Boolean) {
        context.settingsStore.edit { it[WALLPAPER_COLOURS] = on }
    }

    override suspend fun setCheckForUpdates(on: Boolean) {
        context.settingsStore.edit { it[CHECK_FOR_UPDATES] = on }
    }

    override suspend fun lastUpdateCheckMs(): Long =
        stored.first()[LAST_UPDATE_CHECK] ?: 0

    override suspend fun setLastUpdateCheckMs(time: Long) {
        context.settingsStore.edit { it[LAST_UPDATE_CHECK] = time }
    }
}
