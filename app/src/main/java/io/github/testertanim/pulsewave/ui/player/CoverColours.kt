package io.github.testertanim.pulsewave.ui.player

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Enough to tell the colours apart. */
private const val SAMPLE_PIXELS = 48
private const val HUES = 24

/** Text of any size can be read at this contrast. */
private const val READABLE = 4.5f

/** The colour that stands out most on a cover. */
internal data class Accent(val hue: Float, val saturation: Float)

/** Shows [content] in the colours of the cover if [on], once they are known. */
@Composable
internal fun CoverColours(coverUri: String?, on: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val accent by produceState<Accent?>(null, coverUri, on) {
        // The old colours stay until the new ones are known.
        value = if (on && coverUri != null) accentOf(context, coverUri) else null
    }
    val usual = MaterialTheme.colorScheme
    val scheme = remember(accent, usual) { accent?.let(usual::tinted) ?: usual }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Null for a grey cover, or one that cannot be read. */
private suspend fun accentOf(context: Context, coverUri: String): Accent? {
    val request = ImageRequest.Builder(context)
        .data(coverUri)
        .size(SAMPLE_PIXELS)
        // The pixels of a hardware bitmap cannot be read.
        .allowHardware(false)
        .build()
    val image = SingletonImageLoader.get(context).execute(request).image ?: return null
    return withContext(Dispatchers.Default) {
        val bitmap = image.toBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        accentOf(pixels)
    }
}

/** [pixels] are ARGB. Strong colours count for more than pale and dark ones. */
internal fun accentOf(pixels: IntArray): Accent? {
    val weights = FloatArray(HUES)
    val hues = FloatArray(HUES)
    val saturations = FloatArray(HUES)
    for (pixel in pixels) {
        val red = (pixel shr 16 and 0xFF) / 255f
        val green = (pixel shr 8 and 0xFF) / 255f
        val blue = (pixel and 0xFF) / 255f
        val most = max(red, max(green, blue))
        val range = most - min(red, min(green, blue))
        // Range is small for grey, pale and dark alike.
        if (range < 0.12f) continue
        val sector = when (most) {
            red -> ((green - blue) / range + 6) % 6
            green -> (blue - red) / range + 2
            else -> (red - green) / range + 4
        }
        val hue = sector * 60
        val slot = (hue / 360 * HUES).toInt().coerceAtMost(HUES - 1)
        weights[slot] += range
        hues[slot] += hue * range
        saturations[slot] += range / most * range
    }
    val best = weights.indices.maxBy { weights[it] }
    // A few coloured dots on a grey cover do not make it a coloured one.
    if (weights[best] < pixels.size * 0.01f) return null
    return Accent(hues[best] / weights[best], saturations[best] / weights[best])
}

/** This scheme, light or dark as it is, around another colour. */
internal fun ColorScheme.tinted(accent: Accent): ColorScheme {
    val dark = surface.luminance() < 0.5f
    val vivid = accent.saturation.coerceIn(0.35f, 0.75f)
    fun tone(lightness: Float, saturation: Float = vivid) =
        Color.hsl(accent.hue % 360, saturation, lightness)

    /** The first tone from [start], away from [ground], that can be read on it. */
    fun on(ground: Color, start: Float, saturation: Float = vivid): Color {
        val step = if (ground.luminance() < 0.18f) 0.02f else -0.02f
        var lightness = start
        while (contrast(tone(lightness, saturation), ground) < READABLE && lightness in 0.02f..0.98f) {
            lightness = (lightness + step).coerceIn(0f, 1f)
        }
        return tone(lightness, saturation)
    }

    val ground = tone(if (dark) 0.08f else 0.97f, 0.30f)
    val container = tone(if (dark) 0.24f else 0.88f, 0.45f)
    val variant = tone(if (dark) 0.20f else 0.90f, 0.20f)
    val main = on(variant, if (dark) 0.72f else 0.38f)
    return copy(
        primary = main,
        onPrimary = on(main, if (dark) 0.14f else 0.98f, 0.30f),
        primaryContainer = container,
        onPrimaryContainer = on(container, if (dark) 0.90f else 0.14f),
        secondaryContainer = container,
        onSecondaryContainer = on(container, if (dark) 0.90f else 0.14f),
        background = ground,
        onBackground = on(ground, if (dark) 0.92f else 0.10f, 0.10f),
        surface = ground,
        onSurface = on(ground, if (dark) 0.92f else 0.10f, 0.10f),
        surfaceVariant = variant,
        onSurfaceVariant = on(variant, if (dark) 0.80f else 0.28f, 0.12f),
        surfaceContainerLow = tone(if (dark) 0.11f else 0.95f, 0.28f),
        surfaceContainer = tone(if (dark) 0.13f else 0.94f, 0.26f),
        surfaceContainerHigh = tone(if (dark) 0.16f else 0.92f, 0.24f),
        surfaceContainerHighest = variant,
    )
}

/** As the web accessibility guidelines measure it, from 1 to 21. */
internal fun contrast(one: Color, other: Color): Float {
    val lighter = max(one.luminance(), other.luminance())
    val darker = min(one.luminance(), other.luminance())
    return (lighter + 0.05f) / (darker + 0.05f)
}
