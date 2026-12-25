package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.model.AlbumSort
import io.github.testertanim.pulsewave.core.model.ArtistSort
import io.github.testertanim.pulsewave.core.model.GenreSort
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.ReplayGainMode
import io.github.testertanim.pulsewave.core.model.SongKey
import io.github.testertanim.pulsewave.core.model.SongSort
import io.github.testertanim.pulsewave.core.model.Sorting
import io.github.testertanim.pulsewave.core.model.Sound
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Raise this when an older app could no longer read the file correctly. */
private const val FORMAT = 1
private const val APP = "PulseWave"

/** The file is not a backup, or it is damaged. */
class NotABackup(cause: Throwable? = null) : Exception("Not a PulseWave backup", cause)

/** The backup comes from a later version of the app. */
class BackupTooNew : Exception("The backup is from a newer version")

/** A backup as it is written. Playlists and the rest name songs by their place in [songs]. */
@Serializable
data class BackupFile(
    val app: String = "",
    val format: Int = 0,
    val songs: List<SavedSong> = emptyList(),
    val playlists: List<SavedPlaylist> = emptyList(),
    val favourites: List<SavedFavourite> = emptyList(),
    val plays: List<SavedPlay> = emptyList(),
    val settings: SavedSettings? = null,
)

@Serializable
data class SavedSong(
    val folder: String,
    val file: String,
    val size: Long,
    val title: String,
    val artist: String? = null,
    @SerialName("ms") val durationMs: Long,
) {
    fun key() = SongKey(folder, file, size, title, artist, durationMs)
}

@Serializable
data class SavedPlaylist(val name: String, val createdAt: Long, val songs: List<Int>)

@Serializable
data class SavedFavourite(val song: Int, val addedAt: Long)

@Serializable
data class SavedPlay(val song: Int, val at: Long, @SerialName("ms") val listenedMs: Long)

/** Choices are saved by name, so one this version does not know can be left out. */
@Serializable
data class SavedSettings(
    val theme: String? = null,
    val wallpaperColours: Boolean = true,
    val checkForUpdates: Boolean = false,
    val hiddenFolders: List<String> = emptyList(),
    val onlineLyrics: Boolean = false,
    val lyricsStyle: String? = null,
    val skin: String? = null,
    val coverColours: Boolean = false,
    val songSort: SavedSort? = null,
    val albumSort: SavedSort? = null,
    val artistSort: SavedSort? = null,
    val genreSort: SavedSort? = null,
    val equaliserOn: Boolean = false,
    val bands: List<Float> = emptyList(),
    val bassBoost: Float = 0f,
    val replayGain: String? = null,
    val crossfadeSeconds: Int = 0,
) {
    fun sorting() = LibrarySorting(
        songs = songSort.read(SongSort.Title),
        albums = albumSort.read(AlbumSort.Title),
        artists = artistSort.read(ArtistSort.Name),
        genres = genreSort.read(GenreSort.Name),
    )

    fun sound() = Sound(
        equaliserOn = equaliserOn,
        bands = bands,
        bassBoost = bassBoost,
        replayGain = ReplayGainMode.entries.find { it.name == replayGain } ?: ReplayGainMode.Off,
        crossfadeSeconds = crossfadeSeconds,
    ).withinLimits()

    fun themeChoice() = ThemeChoice.entries.find { it.name == theme } ?: ThemeChoice.System

    fun nowPlayingLook() = NowPlayingLook(
        Skin.entries.find { it.name == skin } ?: Skin.Cover,
        coverColours,
    )

    fun lyricsStyleChoice() =
        LyricsStyle.entries.find { it.name == lyricsStyle } ?: LyricsStyle.List

    private inline fun <reified T : Enum<T>> SavedSort?.read(default: T): Sorting<T> {
        val by = this?.let { saved -> enumValues<T>().find { it.name == saved.by } }
        return if (by == null) Sorting(default) else Sorting(by, reversed)
    }

    companion object {
        fun of(
            appearance: Appearance,
            checkForUpdates: Boolean,
            hiddenFolders: Set<String>,
            onlineLyrics: Boolean,
            lyricsStyle: LyricsStyle,
            look: NowPlayingLook,
            sorting: LibrarySorting,
            sound: Sound,
        ) = SavedSettings(
            theme = appearance.theme.name,
            wallpaperColours = appearance.wallpaperColours,
            checkForUpdates = checkForUpdates,
            hiddenFolders = hiddenFolders.sorted(),
            onlineLyrics = onlineLyrics,
            lyricsStyle = lyricsStyle.name,
            skin = look.skin.name,
            coverColours = look.coverColours,
            songSort = sorting.songs.saved(),
            albumSort = sorting.albums.saved(),
            artistSort = sorting.artists.saved(),
            genreSort = sorting.genres.saved(),
            equaliserOn = sound.equaliserOn,
            bands = sound.bands,
            bassBoost = sound.bassBoost,
            replayGain = sound.replayGain.name,
            crossfadeSeconds = sound.crossfadeSeconds,
        )

        private fun Sorting<*>.saved() = SavedSort(by.name, reversed)
    }
}

@Serializable
data class SavedSort(val by: String, val reversed: Boolean = false)

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun BackupFile.toText(): String =
    json.encodeToString(BackupFile.serializer(), copy(app = APP, format = FORMAT))

/** Throws [NotABackup] or [BackupTooNew]. */
internal fun backupFrom(text: String): BackupFile {
    val file = try {
        json.decodeFromString(BackupFile.serializer(), text)
    } catch (error: SerializationException) {
        throw NotABackup(error)
    } catch (error: IllegalArgumentException) {
        throw NotABackup(error)
    }
    if (file.app != APP || file.format < 1) throw NotABackup()
    if (file.format > FORMAT) throw BackupTooNew()
    return file
}
