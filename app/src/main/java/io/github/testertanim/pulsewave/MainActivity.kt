package io.github.testertanim.pulsewave

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.ui.PulseWaveNavigation
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var player: PlayerController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseWaveTheme { PulseWaveNavigation(player) }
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
