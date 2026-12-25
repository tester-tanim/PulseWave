package io.github.testertanim.pulsewave.source.jellyfin

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLParserException
import io.ktor.http.Url
import io.ktor.http.contentType
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Songs asked for at a time, which keeps each answer small enough for a slow server. */
private const val PAGE = 500

/** A listener on a server. [token] is as good as a password, so it is never written to a log. */
data class JellyfinAccount(
    /** Without a slash at the end. */
    val server: String,
    val serverName: String,
    val userId: String,
    val userName: String,
    val token: String,
    /** Names this phone to the server. */
    val deviceId: String,
) {
    override fun toString() = "JellyfinAccount($userName at $server)"
}

enum class JellyfinProblem {
    /** What was typed is not an address, or something else than Jellyfin answers there. */
    Address,
    Network,

    /** The name or password is wrong, or the server has ended the session. */
    SignIn,

    /** The server answered with an error or with something unreadable. */
    Server,
}

class JellyfinFailure(
    val problem: JellyfinProblem,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Talks to Jellyfin's web API. Every call throws [JellyfinFailure]. */
class JellyfinClient(engine: HttpClientEngine, private val version: String) {

    private val http = HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 60_000
        }
    }
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** [address] may leave out `https://`; then both ways are tried, the safe one first. */
    suspend fun signIn(
        address: String,
        user: String,
        password: String,
        deviceId: String,
    ): JellyfinAccount {
        val (server, name) = findServer(address)
        val body = json.encodeToString(Credentials.serializer(), Credentials(user, password))
        val answer = ask(HttpMethod.Post, "$server/Users/AuthenticateByName", identity(deviceId, null), body)
        val session = read { json.decodeFromString(Session.serializer(), answer) }
        return JellyfinAccount(
            server, name, session.user.id, session.user.name, session.accessToken, deviceId,
        )
    }

    /** Ends the session, so that the token is worth nothing any more. */
    suspend fun signOut(account: JellyfinAccount) {
        ask(HttpMethod.Post, "${account.server}/Sessions/Logout", authorization(account))
    }

    /** Every song the listener may play. */
    internal suspend fun songs(account: JellyfinAccount): List<Item> {
        val songs = LinkedHashMap<String, Item>()
        var start = 0
        while (true) {
            val answer = ask(
                HttpMethod.Get,
                "${account.server}/Items",
                authorization(account),
                about = mapOf(
                    "userId" to account.userId,
                    "includeItemTypes" to "Audio",
                    "recursive" to "true",
                    "fields" to "Etag,Genres,DateCreated",
                    // A fixed order, or pages could overlap.
                    "sortBy" to "DateCreated,SortName",
                    "startIndex" to start.toString(),
                    "limit" to PAGE.toString(),
                ),
            )
            val page = read { json.decodeFromString(Items.serializer(), answer) }.items
            page.forEach { songs[it.id] = it }
            if (page.size < PAGE) return songs.values.toList()
            start += page.size
        }
    }

    /** The header that every request for this account needs, also for the music itself. */
    fun authorization(account: JellyfinAccount) = identity(account.deviceId, account.token)

    private fun identity(deviceId: String, token: String?) = buildString {
        append("MediaBrowser Client=\"PulseWave\", Device=\"Android\", ")
        append("DeviceId=\"$deviceId\", Version=\"$version\"")
        if (token != null) append(", Token=\"$token\"")
    }

    /** The address that answers, and what the server calls itself. */
    private suspend fun findServer(address: String): Pair<String, String> {
        val candidates = addressesFor(address)
        var failure: JellyfinFailure? = null
        for (server in candidates) {
            try {
                val answer = ask(HttpMethod.Get, "$server/System/Info/Public", authorization = null)
                val info = json.decodeFromString(ServerInfo.serializer(), answer)
                if (info.id.isNotEmpty()) return server to info.serverName.ifBlank { "Jellyfin" }
                failure = JellyfinFailure(JellyfinProblem.Address, "This is not Jellyfin")
            } catch (error: SerializationException) {
                failure = JellyfinFailure(JellyfinProblem.Address, "This is not Jellyfin", error)
            } catch (error: JellyfinFailure) {
                failure = if (error.problem == JellyfinProblem.Network) {
                    error
                } else {
                    JellyfinFailure(JellyfinProblem.Address, "This is not Jellyfin", error)
                }
            }
        }
        throw checkNotNull(failure)
    }

    private suspend fun ask(
        method: HttpMethod,
        url: String,
        authorization: String?,
        body: String? = null,
        about: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        try {
            val response = http.request(url) {
                this.method = method
                authorization?.let { header(HttpHeaders.Authorization, it) }
                about.forEach { (name, value) -> parameter(name, value) }
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
            when (val status = response.status) {
                HttpStatusCode.OK, HttpStatusCode.NoContent -> response.bodyAsText()
                HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden ->
                    throw JellyfinFailure(JellyfinProblem.SignIn, "The server answered $status")
                else -> throw JellyfinFailure(JellyfinProblem.Server, "The server answered $status")
            }
        } catch (error: IOException) {
            throw JellyfinFailure(JellyfinProblem.Network, "Could not reach the server", error)
        }
    }

    private inline fun <T> read(decode: () -> T): T = try {
        decode()
    } catch (error: SerializationException) {
        throw JellyfinFailure(JellyfinProblem.Server, "The answer could not be read", error)
    }

    @Serializable
    private data class Credentials(
        @SerialName("Username") val user: String,
        @SerialName("Pw") val password: String,
    )

    @Serializable
    private data class ServerInfo(
        @SerialName("Id") val id: String = "",
        @SerialName("ServerName") val serverName: String = "",
    )

    @Serializable
    private data class Session(
        @SerialName("User") val user: User,
        @SerialName("AccessToken") val accessToken: String,
    )

    @Serializable
    private data class User(
        @SerialName("Id") val id: String,
        @SerialName("Name") val name: String = "",
    )

    @Serializable
    private data class Items(@SerialName("Items") val items: List<Item> = emptyList())
}

/** The part of a song's description that the library uses. */
@Serializable
internal data class Item(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("Etag") val etag: String? = null,
    @SerialName("Artists") val artists: List<String>? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: String? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("AlbumPrimaryImageTag") val albumImage: String? = null,
    @SerialName("Genres") val genres: List<String>? = null,
    @SerialName("IndexNumber") val track: Int? = null,
    @SerialName("ParentIndexNumber") val disc: Int? = null,
    @SerialName("ProductionYear") val year: Int? = null,
    /** In units of a ten-thousandth of a millisecond. */
    @SerialName("RunTimeTicks") val ticks: Long? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("DateCreated") val added: String? = null,
)

/** The full addresses that [typed] can stand for. */
internal fun addressesFor(typed: String): List<String> {
    val text = typed.trim().trimEnd('/')
    val candidates = if ("://" in text) listOf(text) else listOf("https://$text", "http://$text")
    val valid = text.isNotEmpty() && ' ' !in text && candidates.all {
        try {
            val url = Url(it)
            url.host.isNotEmpty() && url.protocol.name in setOf("http", "https") &&
                url.encodedQuery.isEmpty() && url.user == null
        } catch (_: URLParserException) {
            false
        }
    }
    if (!valid) throw JellyfinFailure(JellyfinProblem.Address, "Not a web address")
    return candidates
}
