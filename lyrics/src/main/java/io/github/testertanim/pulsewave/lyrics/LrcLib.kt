package io.github.testertanim.pulsewave.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val API = "https://lrclib.net/api"

/** The lengths the service accepts, in seconds. */
private val LENGTHS = 1..3_600

/** How long to stay away when the service is busy but does not say for how long. */
private const val USUAL_WAIT_SECONDS = 30L

/** Between two questions in a row, as the service asks. */
private const val PAUSE_MS = 300L

/** Two recordings this close in length are taken for the same one. */
private const val SAME_LENGTH_MS = 3_000L

/** Lyrics found online. At least one of [synced] and [plain] has words. */
data class OnlineLyrics(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    /** LRC text. */
    val synced: String?,
    val plain: String?,
)

enum class OnlineProblem {
    /** No connection, or none that reaches the service. */
    Network,

    /** The service asked to be left alone for a while. */
    Busy,

    /** The service answered with an error or with something unreadable. */
    Server,
}

class OnlineFailure(
    val problem: OnlineProblem,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * The open lyrics database at lrclib.net. It is sent the title, artist, album and length of
 * a song, and [client], which names this app as the service requires.
 */
class LrcLib(
    engine: HttpClientEngine,
    private val client: String,
    private val nowMs: () -> Long,
) {
    private val http = HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 25_000
        }
    }
    private val json = Json { ignoreUnknownKeys = true }

    /** The service asks for one request at a time. */
    private val oneAtATime = Mutex()
    private var stayAwayUntilMs = 0L

    /** The lyrics of exactly this recording, or null. Throws [OnlineFailure]. */
    suspend fun find(title: String, artist: String, album: String?, durationMs: Long): OnlineLyrics? {
        val seconds = (durationMs / 1_000.0).roundToInt()
        val answer = ask(
            "get",
            "track_name" to title,
            "artist_name" to artist,
            "album_name" to album,
            "duration" to seconds.takeIf { it in LENGTHS }?.toString(),
        ) ?: return null
        return read { json.decodeFromString(Record.serializer(), answer) }.toLyrics()
    }

    /**
     * Like [find], but if this album is not known, also takes the lyrics of the same song
     * at the same length from another one. Throws [OnlineFailure].
     */
    suspend fun findAnywhere(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
    ): OnlineLyrics? {
        find(title, artist, album, durationMs)?.let { return it }
        delay(PAUSE_MS)
        return search(title, artist).rankedFor(durationMs).firstOrNull {
            abs(it.durationMs - durationMs) <= SAME_LENGTH_MS &&
                it.title.equals(title, ignoreCase = true) &&
                it.artist.equals(artist, ignoreCase = true)
        }
    }

    /** Everything that has words and matches. Throws [OnlineFailure]. */
    suspend fun search(title: String, artist: String): List<OnlineLyrics> {
        val answer = ask(
            "search",
            "track_name" to title.trim(),
            "artist_name" to artist.trim().ifEmpty { null },
        ) ?: return emptyList()
        return read { json.decodeFromString<List<Record>>(answer) }.mapNotNull { it.toLyrics() }
    }

    /** Null if there is no such thing. */
    private suspend fun ask(what: String, vararg about: Pair<String, String?>): String? =
        withContext(Dispatchers.IO) {
            oneAtATime.withLock {
                if (nowMs() < stayAwayUntilMs) {
                    throw OnlineFailure(OnlineProblem.Busy, "Still waiting, as the service asked")
                }
                try {
                    val response = http.get("$API/$what") {
                        header(HttpHeaders.UserAgent, client)
                        about.forEach { (name, value) -> value?.let { parameter(name, it) } }
                    }
                    when (val status = response.status) {
                        HttpStatusCode.OK -> response.bodyAsText()
                        HttpStatusCode.NotFound -> null
                        HttpStatusCode.TooManyRequests, HttpStatusCode.ServiceUnavailable -> {
                            stayAway(response.headers[HttpHeaders.RetryAfter])
                            throw OnlineFailure(OnlineProblem.Busy, "The service answered $status")
                        }
                        else -> throw OnlineFailure(OnlineProblem.Server, "The service answered $status")
                    }
                } catch (error: IOException) {
                    throw OnlineFailure(OnlineProblem.Network, "Could not reach the service", error)
                }
            }
        }

    /** A little longer than asked, so that not everybody comes back at the same moment. */
    private fun stayAway(retryAfter: String?) {
        val seconds = retryAfter?.trim()?.toLongOrNull()?.coerceIn(1, 3_600) ?: USUAL_WAIT_SECONDS
        stayAwayUntilMs = nowMs() + (seconds * 1_000 * (1 + Random.nextDouble(0.3))).toLong()
    }

    private inline fun <T> read(decode: () -> T): T = try {
        decode()
    } catch (error: SerializationException) {
        throw OnlineFailure(OnlineProblem.Server, "The answer could not be read", error)
    }

    @Serializable
    private data class Record(
        val id: Long,
        val trackName: String? = null,
        val artistName: String? = null,
        val albumName: String? = null,
        val duration: Double? = null,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    ) {
        /** Null for an instrumental, or words that turn out to be empty. */
        fun toLyrics(): OnlineLyrics? {
            val synced = syncedLyrics?.takeIf { parseLyrics(it) != null }
            val plain = plainLyrics?.takeIf { parseLyrics(it) != null }
            if (synced == null && plain == null) return null
            return OnlineLyrics(
                id = id,
                title = trackName.orEmpty(),
                artist = artistName.orEmpty(),
                album = albumName?.ifBlank { null },
                durationMs = ((duration ?: 0.0) * 1_000).roundToLong(),
                synced = synced,
                plain = plain,
            )
        }
    }
}

/** The best guesses first: the same length, then words with times, then the nearest length. */
fun List<OnlineLyrics>.rankedFor(durationMs: Long): List<OnlineLyrics> {
    fun apart(lyrics: OnlineLyrics) = abs(lyrics.durationMs - durationMs)
    return sortedWith(
        compareBy({ apart(it) > SAME_LENGTH_MS }, { it.synced == null }, ::apart),
    )
}
