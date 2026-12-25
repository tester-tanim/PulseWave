package io.github.testertanim.pulsewave.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinAccount
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val DEVICE = stringPreferencesKey("device")
private val JELLYFIN_SERVER = stringPreferencesKey("jellyfin_server")
private val JELLYFIN_SERVER_NAME = stringPreferencesKey("jellyfin_server_name")
private val JELLYFIN_USER = stringPreferencesKey("jellyfin_user")
private val JELLYFIN_USER_NAME = stringPreferencesKey("jellyfin_user_name")
private val JELLYFIN_TOKEN = stringPreferencesKey("jellyfin_token")
private val JELLYFIN = listOf(
    JELLYFIN_SERVER, JELLYFIN_SERVER_NAME, JELLYFIN_USER, JELLYFIN_USER_NAME, JELLYFIN_TOKEN,
)
private val LASTFM_NAME = stringPreferencesKey("lastfm_name")
private val LASTFM_KEY = stringPreferencesKey("lastfm_key")
private val LASTFM_WAITING = booleanPreferencesKey("lastfm_waiting")

/** [key] lets the app add plays to this listener's profile. */
data class LastFmAccount(val name: String, val key: String) {
    override fun toString() = "LastFmAccount($name)"
}

/**
 * Who is signed in where. What is kept here opens those accounts, so the file is outside
 * what Android copies to the cloud or to another phone, and outside PulseWave's own backups.
 */
@Singleton
class Accounts @Inject constructor(@ApplicationContext context: Context) {

    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    ) { File(context.noBackupFilesDir, "accounts.preferences_pb") }

    /** An unreadable file counts as being signed out. */
    private val stored = store.data.catch { error ->
        if (error !is IOException) throw error
        Log.e("PulseWave", "Could not read the accounts", error)
        emit(emptyPreferences())
    }

    val jellyfin: Flow<JellyfinAccount?> = stored
        .map {
            JellyfinAccount(
                server = it[JELLYFIN_SERVER] ?: return@map null,
                serverName = it[JELLYFIN_SERVER_NAME].orEmpty(),
                userId = it[JELLYFIN_USER] ?: return@map null,
                userName = it[JELLYFIN_USER_NAME].orEmpty(),
                token = it[JELLYFIN_TOKEN] ?: return@map null,
                deviceId = it[DEVICE].orEmpty(),
            )
        }
        .distinctUntilChanged()

    val lastFm: Flow<LastFmAccount?> = stored
        .map {
            LastFmAccount(it[LASTFM_NAME].orEmpty(), it[LASTFM_KEY] ?: return@map null)
        }
        .distinctUntilChanged()

    /** Made up once for this installation; it says nothing about the phone. */
    suspend fun deviceId(): String =
        checkNotNull(
            store.edit { if (it[DEVICE] == null) it[DEVICE] = UUID.randomUUID().toString() }[DEVICE],
        )

    suspend fun setJellyfin(account: JellyfinAccount?) {
        store.edit {
            if (account == null) {
                JELLYFIN.forEach { key -> it.remove(key) }
            } else {
                it[JELLYFIN_SERVER] = account.server
                it[JELLYFIN_SERVER_NAME] = account.serverName
                it[JELLYFIN_USER] = account.userId
                it[JELLYFIN_USER_NAME] = account.userName
                it[JELLYFIN_TOKEN] = account.token
            }
        }
    }

    suspend fun setLastFm(account: LastFmAccount?) {
        store.edit {
            if (account == null) {
                it.remove(LASTFM_NAME)
                it.remove(LASTFM_KEY)
            } else {
                it[LASTFM_NAME] = account.name
                it[LASTFM_KEY] = account.key
            }
        }
    }

    /** Whether the listener was sent to Last.fm and has not come back. */
    suspend fun isWaitingForLastFm(): Boolean = stored.first()[LASTFM_WAITING] == true

    suspend fun setWaitingForLastFm(waiting: Boolean) {
        store.edit { it[LASTFM_WAITING] = waiting }
    }
}
