package io.github.testertanim.pulsewave

import android.net.Uri
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.database.PulseWaveDatabase
import io.github.testertanim.pulsewave.core.database.SongEntity
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlaybackService
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.playback.SleepRequest
import io.github.testertanim.pulsewave.playback.SleepTimer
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
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
            // These are remembered, and would otherwise carry over into the next test.
            player.setShuffle(false)
            player.setRepeat(RepeatMode.Off)
            player.setSpeed(1f)
            player.setSleep(null)
        }
        Thread.sleep(500)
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

    @Test
    fun playNextAndAddToQueueKeepTheirPlaces() {
        play(tone("a"), tone("b"), tone("c"))
        await { it.current?.title == "a" && it.isPlaying }

        onPlayer {
            addToQueue(listOf(tone("last")))
            playNext(listOf(tone("soon"), tone("then")))
        }

        awaitQueue { it == listOf("a", "soon", "then", "b", "c", "last") }
    }

    @Test
    fun shuffleMixesTheQueueAndSwitchingItOffPutsItBack() {
        val names = ('a'..'l').map { it.toString() }
        play(*names.map { tone(it) }.toTypedArray())
        await { it.current?.title == "a" && it.isPlaying }
        onPlayer { setShuffle(false) }
        awaitQueue { it == names }
        onPlayer {
            next()
            next()
        }
        await { it.current?.title == "c" }

        onPlayer { setShuffle(true) }

        // The current song comes first and plays on; the others are mixed.
        awaitQueue { it.first() == "c" && it.size == names.size }
        val mixed = titles()
        assertEquals(names, mixed.sorted())
        assertNotEquals(names - "c", mixed.drop(1))
        await { it.current?.title == "c" && it.isPlaying }
        // What the queue shows is what plays.
        onPlayer { next() }
        await { it.current?.title == mixed[1] }

        onPlayer { addToQueue(listOf(tone("added"))) }
        awaitQueue { it.last() == "added" }
        onPlayer { setShuffle(false) }

        awaitQueue { it == names + "added" }
        await { it.current?.title == mixed[1] }
    }

    @Test
    fun theQueueComesBackAfterThePlayerHasGone() {
        val songs = listOf("one", "two", "three").map { tone(it) }
        // Only songs that the library knows can be restored.
        inDatabase { runBlocking { libraryDao().addSongs(songs) } }
        play(*songs.toTypedArray())
        await { it.current?.title == "one" && it.isPlaying }
        onPlayer { setShuffle(false) }
        awaitQueue { it == listOf("one", "two", "three") }
        onPlayer {
            next()
            setRepeat(RepeatMode.All)
            seekTo(12_000)
            togglePlayPause()
        }
        await { it.current?.title == "two" && !it.isPlaying }
        onPlayer { setShuffle(true) }
        awaitQueue { it.first() == "two" }
        val mixed = titles()

        // Closing the screen and the service throws away the player and everything in it.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { player.disconnect() }
        activity.close()
        app.stopService(Intent(app, PlaybackService::class.java))
        Thread.sleep(2_000)
        activity = ActivityScenario.launch(MainActivity::class.java)

        await { it.current?.title == "two" && it.repeat == RepeatMode.All && it.shuffle }
        awaitQueue { it == mixed }
        await { !it.isPlaying && it.durationMs > 0 }
        assertPosition(12_000)

        // The order from before shuffling came back with it, also without pressing Play.
        onPlayer { setShuffle(false) }
        awaitQueue { it == listOf("one", "two", "three") }
        assertPosition(12_000)

        // And it carries on from there.
        onPlayer { togglePlayPause() }
        await { it.isPlaying }
        assertPosition(12_000)
        inDatabase { openHelper.writableDatabase.execSQL("DELETE FROM song WHERE source = 'test'") }
    }

    @Test
    fun theChosenSpeedIsUsedAndRemembered() {
        play(tone("fast"))
        await { it.current?.title == "fast" && it.isPlaying }

        onPlayer { setSpeed(2f) }

        await { it.speed == 2f }
        val before = position()
        Thread.sleep(3_000)
        assertEquals(6_000.0, (position() - before).toDouble(), 1_500.0)

        // A new player starts at the same speed.
        onPlayer { togglePlayPause() }
        InstrumentationRegistry.getInstrumentation().runOnMainSync { player.disconnect() }
        activity.close()
        app.stopService(Intent(app, PlaybackService::class.java))
        Thread.sleep(2_000)
        activity = ActivityScenario.launch(MainActivity::class.java)
        await { it.speed == 2f }
    }

    @Test
    fun theSleepTimerCanStopAtTheEndOfTheSong() {
        play(tone("first", seconds = 4), tone("second"))
        await { it.current?.title == "first" && it.isPlaying }

        onPlayer { setSleep(SleepRequest.EndOfSong) }
        await { it.sleep == SleepTimer.EndOfSong }

        await { !it.isPlaying && it.sleep == null }
        assertEquals("first", player.state.value.current?.title)
        // Pressing play carries on with the next song.
        onPlayer { togglePlayPause() }
        await { it.current?.title == "second" && it.isPlaying }
    }

    @Test
    fun theSleepTimerPausesAfterItsTime() {
        play(tone("long", seconds = 120))
        await { it.current?.title == "long" && it.isPlaying }
        val set = SystemClock.elapsedRealtime()

        onPlayer { setSleep(SleepRequest.After(1)) }
        await { it.sleep is SleepTimer.At }

        runBlocking {
            withContext(Dispatchers.Main) {
                withTimeoutOrNull(80_000) { player.state.first { !it.isPlaying } } ?: giveUp()
            }
        }
        assertEquals(60_000.0, (SystemClock.elapsedRealtime() - set).toDouble(), 5_000.0)
        await { it.sleep == null }
    }

    private fun position(): Long {
        var position = 0L
        InstrumentationRegistry.getInstrumentation().runOnMainSync { position = player.positionMs }
        return position
    }

    private fun assertPosition(expected: Long) {
        Thread.sleep(500)
        var position = 0L
        InstrumentationRegistry.getInstrumentation().runOnMainSync { position = player.positionMs }
        assertEquals(expected.toDouble(), position.toDouble(), 2_000.0)
    }

    private fun inDatabase(action: PulseWaveDatabase.() -> Unit) {
        val database = PulseWaveDatabase.open(app)
        try {
            database.action()
        } finally {
            database.close()
        }
    }

    private suspend fun LibraryDao.addSongs(songs: List<Song>) = upsertSongs(
        songs.map {
            SongEntity(
                id = it.id.value, source = "test", sourceId = it.title, stamp = "v",
                title = it.title, artist = null, albumId = null, genre = null, trackNo = null,
                discNo = null, durationMs = it.durationMs, uri = it.uri, coverUri = null,
                format = null, dateAdded = 0, available = true, folder = "/test",
                fileName = it.title, sizeBytes = 1,
            )
        },
    )

    private fun onPlayer(action: PlayerController.() -> Unit) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { player.action() }

    private fun titles() = player.queue.value.map { it.title }

    private fun awaitQueue(condition: (List<String>) -> Boolean) = runBlocking {
        withContext(Dispatchers.Main) {
            withTimeoutOrNull(20_000) {
                player.queue.first { queue -> condition(queue.map { it.title }) }
            } ?: giveUp()
        }
    }

    private fun giveUp(): Nothing = throw AssertionError(
        "Gave up waiting at ${player.positionMs} ms in ${player.state.value}; queue ${titles()}",
    )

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
            withTimeoutOrNull(20_000) { player.state.first(condition) } ?: giveUp()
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
