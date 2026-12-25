package io.github.testertanim.pulsewave.source.jellyfin

import io.github.testertanim.pulsewave.core.model.FileStamp
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.ScannedAlbum
import io.github.testertanim.pulsewave.core.model.ScannedSong
import java.time.Instant
import java.time.format.DateTimeParseException

const val JELLYFIN = "jellyfin"

private const val ADDRESS = "$JELLYFIN://song/"
private val ID = Regex("[0-9a-fA-F-]+")

private val TYPES = mapOf(
    "mp3" to "audio/mpeg",
    "flac" to "audio/flac",
    "m4a" to "audio/mp4",
    "mp4" to "audio/mp4",
    "ogg" to "audio/ogg",
    "opus" to "audio/ogg",
    "wav" to "audio/wav",
)

/** Where a song is, and the headers to ask for it with. */
data class JellyfinStream(val url: String, val headers: Map<String, String>)

/** The songs on the server of [account]. Without an account there are none. */
class JellyfinMusicSource(
    private val client: JellyfinClient,
    private val account: suspend () -> JellyfinAccount?,
) : MusicSource {

    override val name = JELLYFIN

    /** The server describes every song when listing them, so nothing is asked twice. */
    private var listed = emptyMap<String, ScannedSong>()

    override suspend fun files(): List<FileStamp> {
        val account = account()
        listed = if (account == null) {
            emptyMap()
        } else {
            client.songs(account).filter { ID.matches(it.id) }
                .associate { it.id to it.toSong(account) }
        }
        return listed.values.map { FileStamp(it.sourceId, it.stamp) }
    }

    override suspend fun read(sourceIds: List<String>): List<ScannedSong> =
        sourceIds.mapNotNull(listed::get).also { listed = emptyMap() }

    /**
     * Turns the address in the library into the one to play from. Null if it is not one of
     * ours. Throws [JellyfinFailure] when signed out.
     */
    suspend fun stream(address: String): JellyfinStream? {
        val id = address.takeIf { it.startsWith(ADDRESS) }?.removePrefix(ADDRESS)
            ?.takeIf(ID::matches) ?: return null
        val account = account()
            ?: throw JellyfinFailure(JellyfinProblem.SignIn, "Signed out of Jellyfin")
        return JellyfinStream(
            "${account.server}/Audio/$id/stream?static=true",
            mapOf("Authorization" to client.authorization(account)),
        )
    }

    private fun Item.toSong(account: JellyfinAccount): ScannedSong {
        val title = name?.ifBlank { null } ?: id
        return ScannedSong(
            sourceId = id,
            // The covers' addresses hold the server's, so another address means reading again.
            stamp = "${etag ?: "$added $title"} ${account.server}",
            title = title,
            artists = artists.orEmpty().filter { it.isNotBlank() },
            album = albumId?.takeIf(ID::matches)?.let { albumId ->
                ScannedAlbum(
                    sourceId = albumId,
                    title = album.orEmpty(),
                    albumArtist = albumArtist?.ifBlank { null },
                    year = year,
                    // The server gives out covers without asking who wants them.
                    coverUri = albumImage?.let {
                        "${account.server}/Items/$albumId/Images/Primary?maxWidth=800&tag=$it"
                    },
                )
            },
            genre = genres?.firstOrNull { it.isNotBlank() },
            trackNumber = track,
            discNumber = disc,
            durationMs = (ticks ?: 0) / 10_000,
            uri = ADDRESS + id,
            format = container?.substringBefore(',')?.lowercase()?.let(TYPES::get),
            addedAtMs = added?.let(::timeOf) ?: 0,
            // Shown in the choice of folders, where it can be switched off as a whole.
            folder = "Jellyfin: ${account.serverName}",
            fileName = id,
            sizeBytes = 0,
        )
    }

    private fun timeOf(text: String): Long? = try {
        Instant.parse(text).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}
