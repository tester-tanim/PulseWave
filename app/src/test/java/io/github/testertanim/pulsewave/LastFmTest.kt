package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.core.database.ScrobbleEntity
import io.github.testertanim.pulsewave.data.LastFmAccount
import io.github.testertanim.pulsewave.scrobble.LastFm
import io.github.testertanim.pulsewave.scrobble.LastFmFailure
import io.github.testertanim.pulsewave.scrobble.LastFmKeys
import io.github.testertanim.pulsewave.scrobble.LastFmProblem
import io.github.testertanim.pulsewave.scrobble.signatureOf
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LastFmTest {

    private val account = LastFmAccount("tester", "session")
    private var answer: () -> String = { "{}" }
    private val engine = MockEngine { respond(answer()) }
    private val lastFm = LastFm(engine, LastFmKeys("key", "secret"), "Test/1")

    private fun play(number: Int) =
        ScrobbleEntity(number * 1_000L + 999, "গান $number", "Artist", null, 180_000)

    @Test
    fun signsTheFieldsInTheOrderOfTheirNames() {
        val expected = MessageDigest.getInstance("MD5")
            .digest("artist[10]yartist[1]xmethodmsecret".toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            expected,
            signatureOf(mapOf("method" to "m", "artist[1]" to "x", "artist[10]" to "y"), "secret"),
        )
    }

    @Test
    fun readsTheSession() = runBlocking {
        answer = { """{"session":{"name":"tester","key":"session","subscriber":0}}""" }
        assertEquals(account, lastFm.signIn("token"))
    }

    @Test
    fun sendsPlaysInOneSignedForm() = runBlocking {
        answer = { """{"scrobbles":{"@attr":{"accepted":2,"ignored":0}}}""" }
        lastFm.scrobble(account, listOf(play(1), play(2)))

        val form = (engine.requestHistory.single().body as FormDataContent).formData
        assertEquals("গান 2", form["track[1]"])
        assertEquals("2", form["timestamp[1]"])
        assertEquals("180", form["duration[0]"])
        assertNull(form["album[0]"])
        val signed = form.names().filter { it != "api_sig" && it != "format" }
            .associateWith { form[it]!! }
        assertEquals(signatureOf(signed, "secret"), form["api_sig"])
    }

    @Test
    fun tellsTheProblemsApart() {
        fun problem(reply: () -> String): LastFmProblem {
            answer = reply
            return assertThrows(LastFmFailure::class.java) {
                runBlocking { lastFm.scrobble(account, listOf(play(1))) }
            }.problem
        }
        assertEquals(LastFmProblem.SignIn, problem { """{"error":9,"message":"x"}""" })
        assertEquals(LastFmProblem.Later, problem { """{"error":29,"message":"x"}""" })
        assertEquals(LastFmProblem.Refused, problem { """{"error":6,"message":"x"}""" })
        assertEquals(LastFmProblem.Later, problem { "<html>" })
        assertEquals(LastFmProblem.Later, problem { throw IOException() })
    }
}
