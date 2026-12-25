package io.github.testertanim.pulsewave.scrobble

import io.github.testertanim.pulsewave.core.database.ScrobbleEntity
import io.github.testertanim.pulsewave.data.LastFmAccount
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.parameters
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val API = "https://ws.audioscrobbler.com/2.0/"

/** The most plays that fit in one request. */
internal const val LARGEST_BATCH = 50

/** The app's own address, to which Last.fm sends the listener back. */
const val LASTFM_RETURN = "pulsewave://lastfm"

/** What identifies this app to Last.fm. Blank in a build that was made without them. */
data class LastFmKeys(val key: String, val secret: String) {
    val present: Boolean get() = key.isNotBlank() && secret.isNotBlank()

    override fun toString() = "LastFmKeys(present=$present)"
}

enum class LastFmProblem {
    /** Trying again later may help. */
    Later,

    /** Last.fm no longer accepts the sign-in, or did not accept it at all. */
    SignIn,

    /** Last.fm will not take this, now or later. */
    Refused,
}

class LastFmFailure(
    val problem: LastFmProblem,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Last.fm's web API. Every call throws [LastFmFailure]. */
class LastFm(engine: HttpClientEngine, private val keys: LastFmKeys, private val client: String) {

    private val http = HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 30_000
        }
    }

    /** Where the listener allows PulseWave to use their account. */
    fun signInPage(): String = "https://www.last.fm/api/auth/?api_key=${keys.key}&cb=$LASTFM_RETURN"

    /** [token] is what Last.fm sent the listener back with. It works once. */
    suspend fun signIn(token: String): LastFmAccount {
        val session = ask(mapOf("method" to "auth.getSession", "token" to token))["session"]
        return try {
            val fields = checkNotNull(session).jsonObject
            LastFmAccount(
                name = fields.getValue("name").jsonPrimitive.content,
                key = fields.getValue("key").jsonPrimitive.content,
            )
        } catch (error: RuntimeException) {
            throw LastFmFailure(LastFmProblem.Later, "The answer could not be read", error)
        }
    }

    /** Adds up to [LARGEST_BATCH] plays. Ones that Last.fm chooses to ignore are not reported. */
    suspend fun scrobble(account: LastFmAccount, plays: List<ScrobbleEntity>) {
        require(plays.size in 1..LARGEST_BATCH)
        val fields = mutableMapOf("method" to "track.scrobble", "sk" to account.key)
        plays.forEachIndexed { index, play ->
            fields["artist[$index]"] = play.artist
            fields["track[$index]"] = play.title
            fields["timestamp[$index]"] = (play.playedAt / 1_000).toString()
            fields["duration[$index]"] = (play.durationMs / 1_000).toString()
            play.album?.ifBlank { null }?.let { fields["album[$index]"] = it }
        }
        ask(fields)
    }

    private suspend fun ask(fields: Map<String, String>): JsonObject = withContext(Dispatchers.IO) {
        val all = fields + ("api_key" to keys.key)
        val text = try {
            http.submitForm(
                API,
                parameters {
                    all.forEach { (name, value) -> append(name, value) }
                    append("api_sig", signatureOf(all, keys.secret))
                    append("format", "json")
                },
            ) { header(HttpHeaders.UserAgent, client) }.bodyAsText()
        } catch (error: IOException) {
            throw LastFmFailure(LastFmProblem.Later, "Could not reach Last.fm", error)
        }
        val answer = try {
            Json.parseToJsonElement(text).jsonObject
        } catch (error: SerializationException) {
            throw LastFmFailure(LastFmProblem.Later, "The answer could not be read", error)
        } catch (error: IllegalArgumentException) {
            throw LastFmFailure(LastFmProblem.Later, "The answer could not be read", error)
        }
        // Errors come with a number, whatever the HTTP status says.
        (answer["error"] as? JsonPrimitive)?.content?.toIntOrNull()?.let {
            throw LastFmFailure(problemOf(it), "Last.fm answered with error $it")
        }
        answer
    }

    private fun problemOf(code: Int) = when (code) {
        // Something went wrong there, it is offline, busy, or asked too often.
        8, 11, 16, 29 -> LastFmProblem.Later
        4, 9, 14, 15 -> LastFmProblem.SignIn
        else -> LastFmProblem.Refused
    }
}

/** The fields in the order of their names, then the secret, as an MD5 sum. */
internal fun signatureOf(fields: Map<String, String>, secret: String): String {
    val text = fields.toSortedMap().entries.joinToString("") { it.key + it.value } + secret
    return MessageDigest.getInstance("MD5").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
