package io.github.testertanim.pulsewave

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.ThemeChoice
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.ui.PulseWaveNavigation
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The shades behind three-button navigation, as androidx.activity uses by default. */
private val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)

/** Holds the appearance across rotations, so that it is there at once. */
@HiltViewModel
class LookViewModel @Inject constructor(settings: AppSettings) : ViewModel() {
    val appearance: StateFlow<Appearance?> =
        settings.appearance.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var player: PlayerController

    private val look: LookViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appearance by look.appearance.collectAsStateWithLifecycle()
            // Nothing is drawn until the choice is known, rather than the wrong colours.
            appearance?.let { chosen ->
                val dark = when (chosen.theme) {
                    ThemeChoice.System -> isSystemInDarkTheme()
                    ThemeChoice.Light -> false
                    ThemeChoice.Dark -> true
                }
                SystemBars(dark)
                PulseWaveTheme(dark, chosen.wallpaperColours) { PulseWaveNavigation(player) }
            }
        }
    }

    /** The icons on the system's bars follow the app's theme, not the system's. */
    @Composable
    private fun SystemBars(dark: Boolean) {
        DisposableEffect(dark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
            )
            onDispose {}
        }
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }

    override fun onStop() {
        // A rotation stops and restarts the activity; keep the connection through it.
        if (!isChangingConfigurations) player.disconnect()
        super.onStop()
    }
}
