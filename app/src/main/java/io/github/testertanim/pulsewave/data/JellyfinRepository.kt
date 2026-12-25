package io.github.testertanim.pulsewave.data

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import io.github.testertanim.pulsewave.core.database.LibraryScanner
import io.github.testertanim.pulsewave.playback.StreamAddress
import io.github.testertanim.pulsewave.playback.StreamAddresses
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinAccount
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinClient
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinFailure
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinMusicSource
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinProblem
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex

/** How often to look for new music on the server by itself. */
private const val LOOK_EVERY_MS = 60 * 60 * 1_000L

/** What there is to say about the listener's Jellyfin server. */
data class JellyfinStatus(
    /** Null when signed out. */
    val account: JellyfinAccount? = null,
    val updating: Boolean = false,
    /** Why the last update failed. */
    val problem: JellyfinProblem? = null,
)

interface JellyfinRepository {
    val status: Flow<JellyfinStatus>

    /** Throws [JellyfinFailure]. The songs follow by themselves. */
    suspend fun signIn(address: String, user: String, password: String)

    /** Forgets the server. Its songs disappear, but stay in playlists. */
    suspend fun signOut()

    /** Brings the songs up to date in the background. */
    fun update()

    /** The same, unless that was done not long ago. */
    fun updateIfDue()
}

@Singleton
class DefaultJellyfinRepository @Inject constructor(
    private val client: JellyfinClient,
    private val source: JellyfinMusicSource,
    private val accounts: Accounts,
    private val scanner: LibraryScanner,
) : JellyfinRepository, StreamAddresses {

    /** Outlives the screen that asked. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val updating = MutableStateFlow(false)
    private val problem = MutableStateFlow<JellyfinProblem?>(null)
    private val oneAtATime = Mutex()

    @Volatile
    private var updatedAtMs: Long? = null

    override val status: Flow<JellyfinStatus> =
        combine(accounts.jellyfin, updating, problem, ::JellyfinStatus)

    override suspend fun signIn(address: String, user: String, password: String) {
        accounts.setJellyfin(client.signIn(address, user, password, accounts.deviceId()))
        update()
    }

    override suspend fun signOut() {
        val account = accounts.jellyfin.first() ?: return
        accounts.setJellyfin(null)
        problem.value = null
        scope.launch {
            try {
                client.signOut(account)
            } catch (error: JellyfinFailure) {
                // The token is forgotten here either way.
                Log.w(TAG, "The Jellyfin server was not told about signing out", error)
            }
        }
        update()
    }

    override fun update() {
        scope.launch {
            // One that is under way may have started before the account changed.
            oneAtATime.lock()
            try {
                scan()
            } finally {
                oneAtATime.unlock()
            }
        }
    }

    override fun updateIfDue() {
        val last = updatedAtMs
        if (last != null && SystemClock.elapsedRealtime() - last < LOOK_EVERY_MS) return
        scope.launch {
            if (accounts.jellyfin.first() == null || !oneAtATime.tryLock()) return@launch
            try {
                scan()
            } finally {
                oneAtATime.unlock()
            }
        }
    }

    private suspend fun scan() {
        updating.value = true
        updatedAtMs = SystemClock.elapsedRealtime()
        try {
            Log.i(TAG, "Jellyfin: ${scanner.scan(source)}")
            problem.value = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: JellyfinFailure) {
            // The songs that are known stay listed.
            Log.w(TAG, "Could not update from Jellyfin", error)
            problem.value = error.problem
        } catch (error: Exception) {
            Log.e(TAG, "Could not save the songs from Jellyfin", error)
            problem.value = JellyfinProblem.Server
        } finally {
            updating.value = false
        }
    }

    override fun find(uri: Uri): StreamAddress? = try {
        // On the player's loading thread, which is there to wait.
        runBlocking { source.stream(uri.toString()) }
            ?.let { StreamAddress(Uri.parse(it.url), it.headers) }
    } catch (error: JellyfinFailure) {
        throw IOException(error)
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
