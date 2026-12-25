package io.github.testertanim.pulsewave

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import io.github.testertanim.pulsewave.ui.player.Accent
import io.github.testertanim.pulsewave.ui.player.accentOf
import io.github.testertanim.pulsewave.ui.player.contrast
import io.github.testertanim.pulsewave.ui.player.tinted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverColoursTest {

    private fun cover(vararg parts: Pair<Long, Int>) =
        parts.flatMap { (colour, count) -> List(count) { colour.toInt() } }.toIntArray()

    @Test
    fun aGreyCoverHasNoColour() {
        assertNull(accentOf(cover(0xFF000000 to 50, 0xFF808080 to 50, 0xFFFFFFFF to 50)))
        assertNull(accentOf(cover(0xFF808080 to 999, 0xFFFF0000 to 1)))
    }

    @Test
    fun aStrongColourWinsOverALargePaleOne() {
        val accent = accentOf(cover(0xFFE8E0D8 to 700, 0xFF0000FF to 200, 0xFF203020 to 100))!!
        assertEquals(240f, accent.hue, 1f)
        assertEquals(1f, accent.saturation, 0.01f)
    }

    @Test
    fun theTextCanBeReadInEveryColour() {
        listOf(lightColorScheme(), darkColorScheme()).forEach { usual ->
            for (hue in 0 until 360 step 5) {
                val scheme = usual.tinted(Accent(hue.toFloat(), 1f))
                listOf(
                    scheme.primary to scheme.surface,
                    scheme.onPrimary to scheme.primary,
                    scheme.onPrimaryContainer to scheme.primaryContainer,
                    scheme.onSurface to scheme.surface,
                    scheme.onSurfaceVariant to scheme.surface,
                    scheme.onSurfaceVariant to scheme.surfaceVariant,
                ).forEachIndexed { pair, (text, ground) ->
                    val found = contrast(text, ground)
                    assertTrue("Hue $hue, pair $pair: $found", found >= 4.5f)
                }
            }
        }
    }
}
