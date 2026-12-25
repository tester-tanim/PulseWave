package io.github.testertanim.pulsewave.playback

import android.os.Bundle

/** How the service tells the app about playback problems. */
internal const val COMMAND_PROBLEM = "io.github.testertanim.pulsewave.PROBLEM"
private const val KEY_TITLE = "title"
private const val KEY_STOPPED = "stopped"

internal fun PlaybackProblem.toBundle() = Bundle().also { bundle ->
    when (this) {
        is PlaybackProblem.Skipped -> bundle.putString(KEY_TITLE, title)
        is PlaybackProblem.Stopped -> {
            bundle.putString(KEY_TITLE, title)
            bundle.putBoolean(KEY_STOPPED, true)
        }
        PlaybackProblem.NotConnected -> Unit
    }
}

internal fun Bundle.toPlaybackProblem(): PlaybackProblem {
    val title = getString(KEY_TITLE).orEmpty()
    return if (getBoolean(KEY_STOPPED)) {
        PlaybackProblem.Stopped(title)
    } else {
        PlaybackProblem.Skipped(title)
    }
}
