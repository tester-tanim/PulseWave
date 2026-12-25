package io.github.testertanim.pulsewave.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")
private val HIDDEN_FOLDERS = stringSetPreferencesKey("hidden_folders")

/** The listener's choices about the library. */
@Singleton
class LibrarySettings @Inject constructor(@ApplicationContext private val context: Context) {

    /** Folders that are switched off. New folders are therefore on. */
    val hiddenFolders: Flow<Set<String>> = context.settingsStore.data
        .map { it[HIDDEN_FOLDERS].orEmpty() }
        .distinctUntilChanged()

    suspend fun setHidden(folder: String, hidden: Boolean) {
        context.settingsStore.edit {
            val current = it[HIDDEN_FOLDERS].orEmpty()
            it[HIDDEN_FOLDERS] = if (hidden) current + folder else current - folder
        }
    }
}
