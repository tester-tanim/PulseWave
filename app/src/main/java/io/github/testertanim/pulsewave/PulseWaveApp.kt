package io.github.testertanim.pulsewave

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.testertanim.pulsewave.crash.CrashLog
import io.github.testertanim.pulsewave.playback.PlayerController
import javax.inject.Inject

@HiltAndroidApp
class PulseWaveApp : Application() {
    @Inject
    lateinit var player: PlayerController

    override fun onCreate() {
        // First, so that a crash while starting up is recorded too.
        CrashLog.of(this).install()
        super.onCreate()
    }
}
