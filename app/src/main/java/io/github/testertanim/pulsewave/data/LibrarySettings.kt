package io.github.testertanim.pulsewave.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.testertanim.pulsewave.core.model.AlbumSort
import io.github.testertanim.pulsewave.core.model.ArtistSort
import io.github.testertanim.pulsewave.core.model.GenreSort
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.SongSort
import io.github.testertanim.pulsewave.core.model.Sorting
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Shared with AppSettings: a file may have only one of these. */
internal val Context.settingsStore by preferencesDataStore(name = "settings")
private val HIDDEN_FOLDERS = stringSetPreferencesKey("hidden_folders")
private val SONG_SORT = stringPreferencesKey("song_sort")
private val ALBUM_SORT = stringPreferencesKey("album_sort")
private val ARTIST_SORT = stringPreferencesKey("artist_sort")
private val GENRE_SORT = stringPreferencesKey("genre_sort")

private const val REVERSED = " reversed"

/** The listener's choices about the library. */
@Singleton
class LibrarySettings @Inject constructor(@ApplicationContext private val context: Context) {

    /** Folders that are switched off. New folders are therefore on. */
    val hiddenFolders: Flow<Set<String>> = context.settingsStore.data
        .map { it[HIDDEN_FOLDERS].orEmpty() }
        .distinctUntilChanged()

    val sorting: Flow<LibrarySorting> = context.settingsStore.data
        .map {
            LibrarySorting(
                songs = it.sorting(SONG_SORT, SongSort.Title),
                albums = it.sorting(ALBUM_SORT, AlbumSort.Title),
                artists = it.sorting(ARTIST_SORT, ArtistSort.Name),
                genres = it.sorting(GENRE_SORT, GenreSort.Name),
            )
        }
        .distinctUntilChanged()

    suspend fun setHidden(folder: String, hidden: Boolean) {
        context.settingsStore.edit {
            val current = it[HIDDEN_FOLDERS].orEmpty()
            it[HIDDEN_FOLDERS] = if (hidden) current + folder else current - folder
        }
    }

    /** Replaces the whole choice, as when a backup is restored. */
    suspend fun setHiddenFolders(folders: Set<String>) {
        context.settingsStore.edit { it[HIDDEN_FOLDERS] = folders }
    }

    suspend fun setSorting(sorting: LibrarySorting) {
        context.settingsStore.edit {
            it[SONG_SORT] = sorting.songs.stored()
            it[ALBUM_SORT] = sorting.albums.stored()
            it[ARTIST_SORT] = sorting.artists.stored()
            it[GENRE_SORT] = sorting.genres.stored()
        }
    }

    private fun Sorting<*>.stored() = if (reversed) by.name + REVERSED else by.name

    /** Falls back to [default] if nothing, or something from another version, is stored. */
    private inline fun <reified T : Enum<T>> Preferences.sorting(
        key: Preferences.Key<String>,
        default: T,
    ): Sorting<T> {
        val stored = this[key] ?: return Sorting(default)
        val name = stored.removeSuffix(REVERSED)
        val by = enumValues<T>().find { it.name == name } ?: return Sorting(default)
        return Sorting(by, reversed = name != stored)
    }
}
