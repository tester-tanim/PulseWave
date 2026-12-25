package io.github.testertanim.pulsewave

import android.app.SearchManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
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
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.ThemeChoice
import io.github.testertanim.pulsewave.playback.MediaTree
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.scrobble.ScrobbleRepository
import io.github.testertanim.pulsewave.ui.PulseWaveNavigation
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    @Inject
    lateinit var tree: MediaTree

    @Inject
    lateinit var scrobbles: ScrobbleRepository

    private val look: LookViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation it is the same intent again.
        if (savedInstanceState == null) handle(intent)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            playFor(intent.getStringExtra(SearchManager.QUERY).orEmpty())
        } else {
            finishSignIn(intent)
        }
    }

    /** Plays what was said to the phone. Nothing said means anything at all. */
    private fun playFor(words: String) {
        lifecycleScope.launch {
            val choice = try {
                tree.choiceFor(words)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PulseWave", "Could not search the library", error)
                null
            }
            if (choice != null) {
                player.play(choice.songs, choice.start)
            } else {
                Toast.makeText(this@MainActivity, R.string.voice_nothing, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** The browser comes back from Last.fm with a token in the address. */
    private fun finishSignIn(intent: Intent) {
        val address = intent.data ?: return
        if (address.scheme != "pulsewave" || address.host != "lastfm") return
        address.getQueryParameter("token")?.let(scrobbles::finishSignIn)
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
