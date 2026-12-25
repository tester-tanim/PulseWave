package io.github.testertanim.pulsewave.source.jellyfin

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyfinTest {

    private val account =
        JellyfinAccount("https://home.example/jf", "Home", "u1", "Tester", "secret", "phone")

    private fun client(handler: MockRequestHandler) =
        MockEngine(handler).let { it to JellyfinClient(it, "1.0") }

    private fun problemOf(call: suspend () -> Unit) =
        assertThrows(JellyfinFailure::class.java) { runBlocking { call() } }.problem

    private fun items(ids: IntRange) =
        ids.joinToString(",", "{\"Items\":[", "]}") { "{\"Id\":\"a$it\",\"Name\":\"Song $it\"}" }

    @Test
    fun understandsWhatPeopleTypeAsAnAddress() {
        assertEquals(listOf("https://a.example", "http://a.example"), addressesFor(" a.example/ "))
        assertEquals(listOf("http://10.0.0.2:8096"), addressesFor("http://10.0.0.2:8096"))
        listOf("", "my server", "ftp://a.example", "https://u:p@a.example").forEach {
            assertEquals(it, JellyfinProblem.Address, problemOf { addressesFor(it) })
        }
    }

    @Test
    fun signsInAtTheAddressThatAnswers() = runBlocking {
        val (engine, client) = client { request ->
            when {
                request.url.protocol.name == "https" -> throw IOException("no https here")
                request.url.encodedPath == "/System/Info/Public" ->
                    respond("""{"Id":"s1","ServerName":"Home","Version":"10"}""")
                else -> respond("""{"User":{"Id":"u1","Name":"Tester"},"AccessToken":"secret"}""")
            }
        }

        val found = client.signIn("home.example:8096", "tester", "pass\"word", "phone")

        assertEquals(account.copy(server = "http://home.example:8096"), found)
        val request = engine.requestHistory.last()
        assertEquals("/Users/AuthenticateByName", request.url.encodedPath)
        assertEquals(
            """{"Username":"tester","Pw":"pass\"word"}""",
            request.body.toByteArray().decodeToString(),
        )
        assertFalse("Token" in request.headers[HttpHeaders.Authorization]!!)
        assertFalse("The token must not reach a log", "secret" in found.toString())
    }

    @Test
    fun tellsTheProblemsApart() {
        val known = """{"Id":"s1"}"""
        assertEquals(
            JellyfinProblem.SignIn,
            problemOf {
                client {
                    if ("Info" in it.url.encodedPath) respond(known)
                    else respond("", HttpStatusCode.Unauthorized)
                }.second.signIn("https://a.example", "x", "y", "phone")
            },
        )
        assertEquals(
            JellyfinProblem.Address,
            problemOf {
                client { respond("<html>") }.second.signIn("https://a.example", "x", "y", "phone")
            },
        )
        assertEquals(
            JellyfinProblem.Network,
            problemOf {
                client { throw IOException() }.second.signIn("https://a.example", "x", "y", "phone")
            },
        )
    }

    @Test
    fun readsEveryPageOfTheLibrary() = runBlocking {
        val (engine, client) = client { request ->
            respond(if (request.url.parameters["startIndex"] == "0") items(1..500) else items(501..503))
        }
        val source = JellyfinMusicSource(client) { account }

        val files = source.files()
        assertEquals(503, files.size)
        assertEquals(listOf("Song 2"), source.read(listOf("a2", "gone")).map { it.title })
        assertEquals(2, engine.requestHistory.size)
        assertEquals("/jf/Items", engine.requestHistory.first().url.encodedPath)
        assertTrue("Token=\"secret\"" in engine.requestHistory.first().headers[HttpHeaders.Authorization]!!)
    }

    @Test
    fun describesASong() = runBlocking {
        val (_, client) = client {
            respond(
                """{"Items":[{"Id":"b1","Name":"গান","Etag":"e","Artists":["A","B"],"Album":"X",
                "AlbumId":"c1","AlbumArtist":"A","AlbumPrimaryImageTag":"t","Genres":["Rock"],
                "IndexNumber":3,"ParentIndexNumber":1,"ProductionYear":2001,
                "RunTimeTicks":1234560000,"Container":"flac",
                "DateCreated":"2024-01-02T03:04:05.1234567Z"}],"TotalRecordCount":1}""",
            )
        }
        val source = JellyfinMusicSource(client) { account }
        source.files()
        val song = source.read(listOf("b1")).single()

        assertEquals("গান", song.title)
        assertEquals(listOf("A", "B"), song.artists)
        assertEquals(123_456, song.durationMs)
        assertEquals("audio/flac", song.format)
        assertEquals(1_704_164_645_123, song.addedAtMs)
        assertEquals(
            "https://home.example/jf/Items/c1/Images/Primary?maxWidth=800&tag=t",
            song.album?.coverUri,
        )
        assertFalse("The library must not hold the token", "secret" in song.toString())

        val stream = source.stream(song.uri)!!
        assertEquals("https://home.example/jf/Audio/b1/stream?static=true", stream.url)
        assertTrue("secret" in stream.headers.getValue("Authorization"))
        assertNull(source.stream("content://media/1"))
        assertNull(source.stream("jellyfin://song/../Users"))
    }

    @Test
    fun withoutAnAccountThereIsNothing() = runBlocking {
        val source = JellyfinMusicSource(client { error("asked") }.second) { null }
        assertTrue(source.files().isEmpty())
        assertEquals(JellyfinProblem.SignIn, problemOf { source.stream("jellyfin://song/a1") })
    }
}
