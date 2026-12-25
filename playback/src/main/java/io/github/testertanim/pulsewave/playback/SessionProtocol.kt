package io.github.testertanim.pulsewave.playback

import android.os.Bundle

/** How the service tells the app about playback problems. */
internal const val COMMAND_PROBLEM = "io.github.testertanim.pulsewave.PROBLEM"
/** How the app sets the sleep timer, and the service says what it is set to. */
internal const val COMMAND_SLEEP = "io.github.testertanim.pulsewave.SLEEP"
private const val KEY_SLEEP_MINUTES = "sleepMinutes"
private const val KEY_SLEEP_ENDS_AT = "sleepEndsAt"
private const val KEY_SLEEP_END_OF_SONG = "sleepEndOfSong"

internal fun SleepRequest?.toBundle() = Bundle().also { bundle ->
    when (this) {
        is SleepRequest.After -> bundle.putInt(KEY_SLEEP_MINUTES, minutes)
        SleepRequest.EndOfSong -> bundle.putBoolean(KEY_SLEEP_END_OF_SONG, true)
        null -> Unit
    }
}

internal fun Bundle.toSleepRequest(): SleepRequest? = when {
    getBoolean(KEY_SLEEP_END_OF_SONG) -> SleepRequest.EndOfSong
    getInt(KEY_SLEEP_MINUTES) > 0 -> SleepRequest.After(getInt(KEY_SLEEP_MINUTES))
    else -> null
}

internal fun SleepTimer?.toExtras() = Bundle().also { bundle ->
    when (this) {
        is SleepTimer.At -> bundle.putLong(KEY_SLEEP_ENDS_AT, endsAtMs)
        SleepTimer.EndOfSong -> bundle.putBoolean(KEY_SLEEP_END_OF_SONG, true)
        null -> Unit
    }
}

internal fun Bundle.toSleepTimer(): SleepTimer? = when {
    getBoolean(KEY_SLEEP_END_OF_SONG) -> SleepTimer.EndOfSong
    containsKey(KEY_SLEEP_ENDS_AT) -> SleepTimer.At(getLong(KEY_SLEEP_ENDS_AT))
    else -> null
}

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
