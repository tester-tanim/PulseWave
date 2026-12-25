package io.github.testertanim.pulsewave.scrobble

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.testertanim.pulsewave.core.database.ScrobbleDao
import io.github.testertanim.pulsewave.core.model.Listen
import io.github.testertanim.pulsewave.data.Accounts
import java.io.IOException
import java.util.concurrent.TimeUnit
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

data class LastFmStatus(
    /** Null when not connected. */
    val name: String? = null,
    /** Plays that have not been sent yet. */
    val waiting: Int = 0,
    val signingIn: Boolean = false,
    /** Why connecting or sending failed the last time. */
    val problem: LastFmProblem? = null,
)

/** Tells Last.fm what was listened to, once the listener has connected their account. */
@Singleton
class ScrobbleRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lastFm: LastFm,
    private val keys: LastFmKeys,
    private val dao: ScrobbleDao,
    private val accounts: Accounts,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val signingIn = MutableStateFlow(false)
    private val problem = MutableStateFlow<LastFmProblem?>(null)

    /** The play that was kept last, as each is reported again when its song ends. */
    @Volatile
    private var last: Pair<String, Long>? = null

    /** False in a build without the keys, which then does not mention Last.fm. */
    val available: Boolean get() = keys.present

    val status: Flow<LastFmStatus> =
        combine(accounts.lastFm, dao.waiting(), signingIn, problem) { account, waiting, busy, wrong ->
            LastFmStatus(account?.name, waiting, busy, wrong)
        }

    /** The page to open in a browser. */
    suspend fun startSignIn(): String {
        problem.value = null
        accounts.setWaitingForLastFm(true)
        return lastFm.signInPage()
    }

    /** The browser came back. Any app can send such a link, so only an awaited one counts. */
    fun finishSignIn(token: String) {
        scope.launch {
            signingIn.value = true
            try {
                if (!available || !accounts.isWaitingForLastFm()) return@launch
                accounts.setWaitingForLastFm(false)
                accounts.setLastFm(lastFm.signIn(token))
                problem.value = null
            } catch (error: LastFmFailure) {
                Log.w(TAG, "Could not connect to Last.fm", error)
                problem.value = error.problem
            } catch (error: IOException) {
                Log.e(TAG, "Could not save the Last.fm account", error)
                problem.value = LastFmProblem.Later
            } finally {
                signingIn.value = false
            }
        }
    }

    /** Forgets the account, and the plays that were not sent. */
    suspend fun signOut() {
        accounts.setLastFm(null)
        accounts.setWaitingForLastFm(false)
        dao.clear()
        problem.value = null
    }

    /** Keeps a play and sends it as soon as there is a connection. Returns at once. */
    fun heard(listen: Listen) {
        if (!available) return
        val play = listen.songId.value to listen.playedAt
        if (play == last) return
        last = play
        scope.launch {
            try {
                if (accounts.lastFm.first() == null) return@launch
                dao.add(listen.songId.value, listen.playedAt)
                scheduleSending()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Never in the way of the music.
                Log.e(TAG, "Could not keep a play for Last.fm", error)
            }
        }
    }

    private fun scheduleSending() {
        val work = OneTimeWorkRequestBuilder<ScrobbleWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("scrobble", ExistingWorkPolicy.KEEP, work)
    }

    /** Sends everything that is waiting. False if it should be tried again later. */
    internal suspend fun send(): Boolean {
        val account = accounts.lastFm.first() ?: return true
        while (true) {
            val plays = dao.oldest(LARGEST_BATCH)
            if (plays.isEmpty()) return true
            try {
                lastFm.scrobble(account, plays)
                problem.value = null
            } catch (error: LastFmFailure) {
                Log.w(TAG, "Could not send plays to Last.fm", error)
                problem.value = error.problem
                when (error.problem) {
                    LastFmProblem.Later -> return false
                    // They wait until the listener has connected again.
                    LastFmProblem.SignIn -> return true
                    // Or they would hold up every later one.
                    LastFmProblem.Refused -> Unit
                }
            }
            dao.remove(plays.map { it.playedAt })
        }
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}

/** Runs when there is a connection, also with the app closed. */
class ScrobbleWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Needs {
        fun scrobbles(): ScrobbleRepository
    }

    override suspend fun doWork(): Result {
        val scrobbles = EntryPointAccessors.fromApplication(applicationContext, Needs::class.java)
            .scrobbles()
        return if (scrobbles.send()) Result.success() else Result.retry()
    }
}
