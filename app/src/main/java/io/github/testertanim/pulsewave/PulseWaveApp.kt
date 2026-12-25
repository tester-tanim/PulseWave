package io.github.testertanim.pulsewave

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.testertanim.pulsewave.playback.PlayerController
import javax.inject.Inject

@HiltAndroidApp
class PulseWaveApp : Application() {
    @Inject
    lateinit var player: PlayerController
}
