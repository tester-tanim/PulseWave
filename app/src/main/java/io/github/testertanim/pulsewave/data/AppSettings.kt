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

private val ONLINE_LYRICS = booleanPreferencesKey("online_lyrics")
private val LYRICS_STYLE = stringPreferencesKey("lyrics_style")
private val SKIN = stringPreferencesKey("skin")
private val COVER_COLOURS = booleanPreferencesKey("cover_colours")
private val ANDROID_AUTO = booleanPreferencesKey("android_auto")

/** All lines, the same but larger, or only the one being sung. */
enum class LyricsStyle { List, Large, Focus }

/** What Now Playing draws in the place of the cover. */
enum class Skin { Cover, Vinyl, Cassette }

data class NowPlayingLook(
    val skin: Skin = Skin.Cover,
    /** Whether the page takes its colours from the cover. */
    val coverColours: Boolean = false,
)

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

    /** Whether to look online for lyrics that a song does not bring. Off unless switched on. */
    val onlineLyrics: Flow<Boolean>
    val lyricsStyle: Flow<LyricsStyle>
    val nowPlayingLook: Flow<NowPlayingLook>

    /** Whether a car may show the library. */
    val androidAuto: Flow<Boolean>

    suspend fun setTheme(theme: ThemeChoice)
    suspend fun setWallpaperColours(on: Boolean)
    suspend fun setCheckForUpdates(on: Boolean)
    suspend fun setOnlineLyrics(on: Boolean)
    suspend fun setLyricsStyle(style: LyricsStyle)
    suspend fun setNowPlayingLook(look: NowPlayingLook)
    suspend fun setAndroidAuto(on: Boolean)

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

    override val onlineLyrics: Flow<Boolean> = stored
        .map { it[ONLINE_LYRICS] ?: false }
        .distinctUntilChanged()

    override val lyricsStyle: Flow<LyricsStyle> = stored
        .map {
            LyricsStyle.entries.find { style -> style.name == it[LYRICS_STYLE] } ?: LyricsStyle.List
        }
        .distinctUntilChanged()

    override val nowPlayingLook: Flow<NowPlayingLook> = stored
        .map {
            NowPlayingLook(
                skin = Skin.entries.find { skin -> skin.name == it[SKIN] } ?: Skin.Cover,
                coverColours = it[COVER_COLOURS] ?: false,
            )
        }
        .distinctUntilChanged()

    override val androidAuto: Flow<Boolean> = stored
        .map { it[ANDROID_AUTO] ?: true }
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

    override suspend fun setOnlineLyrics(on: Boolean) {
        context.settingsStore.edit { it[ONLINE_LYRICS] = on }
    }

    override suspend fun setLyricsStyle(style: LyricsStyle) {
        context.settingsStore.edit { it[LYRICS_STYLE] = style.name }
    }

    override suspend fun setNowPlayingLook(look: NowPlayingLook) {
        context.settingsStore.edit {
            it[SKIN] = look.skin.name
            it[COVER_COLOURS] = look.coverColours
        }
    }

    override suspend fun setAndroidAuto(on: Boolean) {
        context.settingsStore.edit { it[ANDROID_AUTO] = on }
    }

    override suspend fun lastUpdateCheckMs(): Long =
        stored.first()[LAST_UPDATE_CHECK] ?: 0

    override suspend fun setLastUpdateCheckMs(time: Long) {
        context.settingsStore.edit { it[LAST_UPDATE_CHECK] = time }
    }
}
