package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.ui.player.formatDuration
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {
    @Test
    fun `formats minutes and hours`() {
        assertEquals("0:00", formatDuration(-5, Locale.US))
        assertEquals("0:07", formatDuration(7_900, Locale.US))
        assertEquals("3:25", formatDuration(205_000, Locale.US))
        assertEquals("1:02:03", formatDuration(3_723_000, Locale.US))
    }
}
