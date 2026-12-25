package io.github.testertanim.pulsewave

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.player.NowPlayingScreen
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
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
    }

    private val player = FakePlayer()

    private fun show(width: Int, height: Int) {
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)),
            ) {
                PulseWaveTheme {
                    NowPlayingScreen(player, SnackbarHostState(), onBack = {})
                }
            }
        }
    }

    private fun useTheControls() {
        compose.onNodeWithText("Loaded").performScrollTo().assertIsDisplayed()
        listOf("Previous song", "Play", "Next song").forEach {
            compose.onNodeWithContentDescription(it).performScrollTo().performClick()
        }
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
}
