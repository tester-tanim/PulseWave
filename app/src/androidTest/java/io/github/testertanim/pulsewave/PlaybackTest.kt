package io.github.testertanim.pulsewave

import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.testertanim.pulsewave.core.database.PulseWaveDatabase
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Drives the real service and player with generated files. */
class PlaybackTest {

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        as PulseWaveApp
    private lateinit var activity: ActivityScenario<MainActivity>
    private lateinit var player: PlayerController
    private lateinit var scope: CoroutineScope
    private val problems = mutableListOf<PlaybackProblem>()

    @Before
    fun setUp() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        player = app.player
        scope = CoroutineScope(Dispatchers.Main.immediate)
        scope.launch { player.problems.collect { problems += it } }
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            if (player.state.value.isPlaying) player.togglePlayPause()
        }
        scope.cancel()
        activity.close()
    }

    @Test
    fun aDamagedFileIsSkipped() {
        play(damaged("bad"), tone("good"))

        await { it.current?.title == "good" && it.isPlaying }

        assertEquals(listOf<PlaybackProblem>(PlaybackProblem.Skipped("bad")), problems.toList())
    }

    @Test
    fun threeDamagedFilesInARowStopPlayback() {
        play(damaged("one"), damaged("two"), damaged("three"), tone("never"))

        await { !it.isPlaying && it.current?.title == "three" }
        runBlocking {
            withTimeout(10_000) {
                while (problems.size < 3) kotlinx.coroutines.delay(50)
            }
        }

        assertEquals(
            listOf(
                PlaybackProblem.Skipped("one"),
                PlaybackProblem.Skipped("two"),
                PlaybackProblem.Stopped("three"),
            ),
            problems.toList(),
        )
    }

    @Test
    fun aSongHeardForHalfItsLengthGoesIntoTheHistory() {
        // Four seconds long, so it counts after two.
        play(tone("heard", seconds = 4))

        val database = PulseWaveDatabase.open(app)
        try {
            runBlocking {
                withTimeout(20_000) {
                    while (database.plays("local:heard") == 0) kotlinx.coroutines.delay(200)
                }
            }
        } finally {
            database.close()
        }
    }

    private fun PulseWaveDatabase.plays(songId: String): Int =
        openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM play_history WHERE songId = ?", arrayOf<Any>(songId))
            .use {
                it.moveToFirst()
                it.getInt(0)
            }

    private fun play(vararg songs: Song) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            player.play(songs.toList(), 0)
        }

    private fun await(condition: (PlayerState) -> Boolean) = runBlocking {
        withContext(Dispatchers.Main) {
            withTimeout(20_000) { player.state.first(condition) }
        }
    }

    private fun damaged(name: String) =
        song(name, File(app.cacheDir, "$name.mp3").apply { writeText("this is not music") })

    /** Silence as a WAV file. */
    private fun tone(name: String, seconds: Int = 30): Song {
        val rate = 8_000
        val dataSize = rate * 2 * seconds
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        buffer.putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(dataSize)
        return song(name, File(app.cacheDir, "$name.wav").apply { writeBytes(buffer.array()) })
    }

    private fun song(name: String, file: File) = Song(
        SongId.of("local", name), name, null, null, 30_000, Uri.fromFile(file).toString(), null,
    )
}
