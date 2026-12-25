package io.github.testertanim.pulsewave

import android.app.Application
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.playback.Media3PlayerController
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.source.local.LocalMusicSource

/** Holds the objects that live as long as the app. */
class PulseWaveApp : Application() {
    val library by lazy { LibraryRepository(LocalMusicSource(contentResolver)) }
    val player: PlayerController by lazy { Media3PlayerController(this) }
}
