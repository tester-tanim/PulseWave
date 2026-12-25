package io.github.testertanim.pulsewave.lyrics

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LrcLibTest {

    private var now = 0L

    private fun service(handler: MockRequestHandler) =
        MockEngine(handler).let { it to LrcLib(it, "Test/1", nowMs = { now }) }

    private fun problemOf(call: suspend () -> Unit): OnlineProblem =
        assertThrows(OnlineFailure::class.java) { runBlocking { call() } }.problem

    private fun record(id: Int, duration: Double, synced: String?, plain: String?) = """
        {"id":$id,"name":"গান","trackName":"গান","artistName":"A","albumName":"","duration":$duration,
        "instrumental":false,"plainLyrics":${plain?.let { "\"$it\"" }},
        "syncedLyrics":${synced?.let { "\"$it\"" }},"lyricsfile":"x"}
    """

    @Test
    fun asksForTheExactSong() = runBlocking {
        val (engine, lrcLib) = service { respond(record(7, 61.4, "[00:01.00]এক", "এক")) }

        val found = lrcLib.find("গান & co", "A", album = null, durationMs = 61_400)

        assertEquals(OnlineLyrics(7, "গান", "A", null, 61_400, "[00:01.00]এক", "এক"), found)
        val request = engine.requestHistory.single()
        assertEquals("lrclib.net", request.url.host)
        assertEquals("/api/get", request.url.encodedPath)
        assertEquals("গান & co", request.url.parameters["track_name"])
        assertEquals("61", request.url.parameters["duration"])
        assertNull(request.url.parameters["album_name"])
        assertEquals("Test/1", request.headers[HttpHeaders.UserAgent])
    }

    @Test
    fun anUnknownSongIsNotAnError() = runBlocking {
        val (_, lrcLib) = service { respond("""{"statusCode":404}""", HttpStatusCode.NotFound) }
        assertNull(lrcLib.find("x", "y", "z", 1_000))
        assertEquals(emptyList<OnlineLyrics>(), lrcLib.search("x", ""))
    }

    @Test
    fun takesTheSameSongFromAnotherAlbum() = runBlocking {
        val (_, lrcLib) = service { request ->
            if (request.url.encodedPath == "/api/get") {
                respond("{}", HttpStatusCode.NotFound)
            } else {
                respond("[${record(1, 200.0, null, "longer")},${record(2, 62.0, null, "right")}]")
            }
        }
        assertEquals(2L, lrcLib.findAnywhere("গান", "a", "Mine", 61_000)?.id)
        assertNull(lrcLib.findAnywhere("Another", "a", "Mine", 61_000))
    }

    @Test
    fun leavesOutResultsWithoutWords() = runBlocking {
        val (_, lrcLib) = service {
            respond("[${record(1, 1.0, null, null)},${record(2, 1.0, null, "words")}]")
        }
        assertEquals(listOf(2L), lrcLib.search("x", "y").map { it.id })
    }

    @Test
    fun staysAwayForAsLongAsTheServiceAsks() {
        var busy = true
        val (engine, lrcLib) = service {
            if (busy) {
                respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "10"))
            } else {
                respond("[]")
            }
        }
        assertEquals(OnlineProblem.Busy, problemOf { lrcLib.search("x", "") })
        busy = false
        now = 9_999
        assertEquals(OnlineProblem.Busy, problemOf { lrcLib.search("x", "") })
        assertEquals(1, engine.requestHistory.size)
        // Up to 30 percent longer than asked.
        now = 13_001
        runBlocking { lrcLib.search("x", "") }
        assertEquals(2, engine.requestHistory.size)
    }

    @Test
    fun tellsTheProblemsApart() {
        assertEquals(
            OnlineProblem.Network,
            problemOf { service { throw IOException("offline") }.second.search("x", "") },
        )
        assertEquals(
            OnlineProblem.Server,
            problemOf {
                service { respond("", HttpStatusCode.InternalServerError) }.second.search("x", "")
            },
        )
        assertEquals(
            OnlineProblem.Server,
            problemOf { service { respond("<html>") }.second.search("x", "") },
        )
    }

    @Test
    fun putsTheLikeliestResultFirst() {
        fun result(id: Long, durationMs: Long, synced: Boolean) =
            OnlineLyrics(id, "t", "a", null, durationMs, "[00:01.00]x".takeIf { synced }, "x")
        val ranked = listOf(
            result(1, 200_000, synced = true),
            result(2, 100_000, synced = false),
            result(3, 102_000, synced = true),
            result(4, 101_000, synced = true),
        ).rankedFor(100_000)
        assertEquals(listOf(4L, 3L, 2L, 1L), ranked.map { it.id })
    }
}
