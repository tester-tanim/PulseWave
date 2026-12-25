package io.github.testertanim.pulsewave

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import dagger.hilt.android.HiltAndroidApp
import io.github.testertanim.pulsewave.crash.CrashLog
import io.github.testertanim.pulsewave.playback.PlayerController
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import javax.inject.Inject

@HiltAndroidApp
class PulseWaveApp : Application(), SingletonImageLoader.Factory {
    @Inject
    lateinit var player: PlayerController

    override fun onCreate() {
        // First, so that a crash while starting up is recorded too.
        CrashLog.of(this).install()
        super.onCreate()
    }

    /** Loads covers from the phone, and from the listener's own server. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory(httpClient = { HttpClient(Android) })) }
            .build()
}
