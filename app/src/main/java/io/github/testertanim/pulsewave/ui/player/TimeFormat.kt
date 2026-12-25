package io.github.testertanim.pulsewave.ui.player

import java.util.Locale

/** 0:07, 3:25 or 1:02:03, in the digits of [locale]. */
fun formatDuration(durationMs: Long, locale: Locale = Locale.getDefault()): String {
    val seconds = durationMs.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) {
        String.format(locale, "%d:%02d:%02d", seconds / 3600, seconds % 3600 / 60, seconds % 60)
    } else {
        String.format(locale, "%d:%02d", seconds / 60, seconds % 60)
    }
}
