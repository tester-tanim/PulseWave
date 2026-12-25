package io.github.testertanim.pulsewave

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.playback.QueueItem
import io.github.testertanim.pulsewave.playback.SleepRequest
import io.github.testertanim.pulsewave.playback.SleepTimer
import io.github.testertanim.pulsewave.ui.player.NowPlayingActions
import io.github.testertanim.pulsewave.ui.player.NowPlayingScreen
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NowPlayingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private class FakePlayer : PlayerController {
        val events = mutableListOf<String>()
        override val state = MutableStateFlow(
            PlayerState(
                current = CurrentSong(SongId("local:1"), "Loaded", "Someone", null),
                durationMs = 61_000,
                hasNext = true,
            ),
        )
        override val queue = MutableStateFlow(emptyList<QueueItem>())
        override val problems = emptyFlow<PlaybackProblem>()
        override val positionMs = 5_000L
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun play(songs: List<Song>, startIndex: Int) = Unit
        override fun togglePlayPause() {
            events += "toggle"
        }
        override fun next() {
            events += "next"
        }
        override fun previous() {
            events += "previous"
        }
        override fun seekTo(positionMs: Long) = Unit
        override fun playNext(songs: List<Song>) = Unit
        override fun addToQueue(songs: List<Song>) = Unit
        override fun playFromQueue(key: Long) = Unit
        override fun moveInQueue(key: Long, toIndex: Int) = Unit
        override fun removeFromQueue(key: Long) = Unit
        override fun setShuffle(on: Boolean) {
            events += "shuffle $on"
            state.update { it.copy(shuffle = on) }
        }
        override fun setRepeat(mode: RepeatMode) {
            events += "repeat $mode"
            state.update { it.copy(repeat = mode) }
        }
        override fun setSpeed(speed: Float) {
            events += "speed $speed"
            state.update { it.copy(speed = speed) }
        }
        override fun setSleep(request: SleepRequest?) {
            events += "sleep $request"
            val timer = if (request == SleepRequest.EndOfSong) SleepTimer.EndOfSong else null
            state.update { it.copy(sleep = timer) }
        }
    }

    private val player = FakePlayer()

    private fun show(width: Int, height: Int) {
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)),
            ) {
                PulseWaveTheme {
                    NowPlayingScreen(
                        player,
                        SnackbarHostState(),
                        favourites = emptySet(),
                        NowPlayingActions(
                            back = {},
                            openQueue = { player.events += "queue" },
                            setFavourite = { id, on -> player.events += "favourite ${id.value} $on" },
                            addToPlaylist = { player.events += "add ${it.value}" },
                            openLyrics = { player.events += "lyrics" },
                        ),
                    )
                }
            }
        }
    }

    private fun tap(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun useTheControls() {
        compose.onNodeWithText("Loaded").performScrollTo().assertIsDisplayed()
        listOf("Previous song", "Play", "Next song").forEach { tap(it) }
        assertEquals(listOf("previous", "toggle", "next"), player.events)
    }

    @Test
    fun worksUpright() {
        show(360, 640)
        useTheControls()
    }

    @Test
    fun worksSideways() {
        show(720, 360)
        useTheControls()
    }

    @Test
    fun worksInASmallWideWindow() {
        show(320, 240)
        useTheControls()
    }

    @Test
    fun shuffleAndRepeatShowWhatTheyDo() {
        show(360, 640)

        compose.onNodeWithContentDescription("Shuffle").performScrollTo().assertIsOff()
        tap("Shuffle")
        compose.onNodeWithContentDescription("Shuffle").assertIsOn()
        tap("Repeat is off")
        tap("Repeat all songs")
        tap("Repeat this song")

        assertEquals(
            listOf("shuffle true", "repeat All", "repeat One", "repeat Off"),
            player.events,
        )
    }

    @Test
    fun theSongCanBeKeptAndTheQueueOpened() {
        show(360, 640)

        tap("Favourite")
        tap("Add to playlist")
        tap("Queue")

        assertEquals(listOf("favourite local:1 true", "add local:1", "queue"), player.events)
    }

    @Test
    fun lyricsSpeedAndSleepTimerAreAtHand() {
        show(360, 640)

        tap("Lyrics")
        tap("Speed 1×")
        compose.onNodeWithText("1.5×").performClick()
        compose.onNodeWithContentDescription("Speed 1.5×").assertExists()
        tap("Sleep timer")
        compose.onNodeWithText("At the end of this song").performClick()
        compose.onNodeWithContentDescription("Sleep timer on").assertExists()

        assertEquals(listOf("lyrics", "speed 1.5", "sleep EndOfSong"), player.events)
    }
}
