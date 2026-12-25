package io.github.testertanim.pulsewave.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.testertanim.pulsewave.data.Skin
import io.github.testertanim.pulsewave.playback.CurrentSong
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** 33⅓ turns a minute. */
private const val RECORD_TURN_MS = 1_800
private const val REEL_TURN_MS = 3_600

private val BLACK_VINYL = Color(0xFF141416)
private val GROOVE = Color(0xFF2A2A2E)
private val METAL = Color(0xFFC9CCD1)
private val METAL_SHADE = Color(0xFF7B7F87)
private val TAPE = Color(0xFF3A2A22)

/**
 * What is drawn in the place of the cover, in a square. Everything it says is also written
 * below it, so TalkBack passes over it.
 */
@Composable
internal fun SkinArt(
    skin: Skin,
    song: CurrentSong,
    isPlaying: Boolean,
    durationMs: Long,
    positionMs: () -> Long,
    modifier: Modifier = Modifier,
) {
    if (skin == Skin.Cover) {
        CoverArt(song.coverUri, modifier)
        return
    }
    val progress = rememberProgress(song, durationMs, positionMs)
    Box(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (skin == Skin.Vinyl) {
            Vinyl(song, isPlaying, progress)
        } else {
            Cassette(song, isPlaying, progress)
        }
    }
}

/** How much of the song has gone by, from 0 to 1. */
@Composable
private fun rememberProgress(
    song: CurrentSong,
    durationMs: Long,
    positionMs: () -> Long,
): FloatState {
    val lifecycleOwner = LocalLifecycleOwner.current
    val position by rememberUpdatedState(positionMs)
    val progress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(song.queueKey, durationMs, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                progress.floatValue = if (durationMs > 0) {
                    (position().toFloat() / durationMs).coerceIn(0f, 1f)
                } else {
                    0f
                }
                delay(1_000)
            }
        }
    }
    return progress
}

/** A record with the cover as its label. The arm moves inwards as the song goes by. */
@Composable
private fun Vinyl(song: CurrentSong, isPlaying: Boolean, progress: FloatState) {
    val turning = rememberTurning(isPlaying, RECORD_TURN_MS)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val record = maxWidth * 0.94f
        // Drawn once; only the light on it and the label seem to move.
        Canvas(Modifier.size(record)) {
            drawCircle(BLACK_VINYL)
            var radius = size.minDimension * 0.23f
            var groove = 0
            while (radius < size.minDimension * 0.485f) {
                // A wider gap now and then, as between the songs of a side.
                drawCircle(GROOVE, radius, style = Stroke(if (groove % 9 == 0) 2.5f else 1f))
                radius += size.minDimension * 0.0085f
                groove++
            }
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.10f to Color.White.copy(alpha = 0.14f),
                    0.20f to Color.Transparent,
                    0.50f to Color.Transparent,
                    0.60f to Color.White.copy(alpha = 0.14f),
                    0.70f to Color.Transparent,
                    1f to Color.Transparent,
                ),
            )
        }
        Box(
            Modifier
                .size(record * 0.42f)
                .graphicsLayer { rotationZ = turning.floatValue * 360f },
            contentAlignment = Alignment.Center,
        ) {
            CoverArt(
                song.coverUri,
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
        Box(
            Modifier
                .size(record * 0.03f)
                .background(MaterialTheme.colorScheme.surface, CircleShape),
        )
        Canvas(Modifier.fillMaxSize()) { drawArm(progress.floatValue) }
    }
}

/** The arm turns on a point at the top right. */
private fun DrawScope.drawArm(progress: Float) {
    val side = size.minDimension
    val pivot = Offset(side * 0.93f, side * 0.09f)
    val length = side * 0.66f
    // From the outer groove to the edge of the label.
    rotate(degrees = 13f + 20f * progress, pivot = pivot) {
        val tip = Offset(pivot.x, pivot.y + length)
        drawLine(METAL_SHADE, pivot, tip, strokeWidth = side * 0.018f, cap = StrokeCap.Round)
        drawLine(METAL, pivot, tip, strokeWidth = side * 0.010f, cap = StrokeCap.Round)
        drawRoundRect(
            METAL_SHADE,
            topLeft = Offset(tip.x - side * 0.02f, tip.y - side * 0.03f),
            size = Size(side * 0.04f, side * 0.08f),
            cornerRadius = CornerRadius(side * 0.008f),
        )
    }
    drawCircle(METAL_SHADE, side * 0.05f, pivot)
    drawCircle(METAL, side * 0.032f, pivot)
}

/** A cassette. The tape winds from the left reel to the right one as the song goes by. */
@Composable
private fun Cassette(song: CurrentSong, isPlaying: Boolean, progress: FloatState) {
    val turning = rememberTurning(isPlaying, REEL_TURN_MS)
    val colours = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.58f),
    ) {
        val width = maxWidth
        val height = maxHeight
        val shell = lerp(colours.primaryContainer, Color.Black, 0.12f)
        val edge = lerp(shell, Color.Black, 0.35f)
        Canvas(Modifier.fillMaxSize()) {
            val corner = CornerRadius(size.width * 0.035f)
            drawRoundRect(edge, cornerRadius = corner)
            val rim = size.width * 0.008f
            drawRoundRect(
                shell,
                topLeft = Offset(rim, rim),
                size = Size(size.width - 2 * rim, size.height - 2 * rim),
                cornerRadius = corner,
            )
            // Four screws, and the thicker part at the bottom with its holes.
            listOf(0.04f to 0.06f, 0.96f to 0.06f, 0.04f to 0.94f, 0.96f to 0.94f)
                .forEach { (x, y) ->
                    drawCircle(METAL_SHADE, size.width * 0.013f, Offset(size.width * x, size.height * y))
                }
            drawRoundRect(
                edge,
                topLeft = Offset(size.width * 0.22f, size.height * 0.84f),
                size = Size(size.width * 0.56f, size.height * 0.16f),
                cornerRadius = CornerRadius(size.width * 0.015f),
                alpha = 0.5f,
            )
            listOf(0.30f, 0.42f, 0.58f, 0.70f).forEach {
                drawCircle(Color.Black, size.width * 0.012f, Offset(size.width * it, size.height * 0.92f))
            }
        }
        Column(
            Modifier
                .padding(horizontal = width * 0.07f, vertical = height * 0.08f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(colours.surface)
                .height(height * 0.68f)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colours.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The window, behind which the reels turn.
        val windowWidth = width * 0.62f
        val windowHeight = height * 0.34f
        Canvas(
            Modifier
                .offset(x = (width - windowWidth) / 2, y = height * 0.33f)
                .size(windowWidth, windowHeight)
                .clip(RoundedCornerShape(percent = 50))
                .background(edge),
        ) {
            val left = Offset(size.width * 0.22f, size.height / 2)
            val right = Offset(size.width * 0.78f, size.height / 2)
            val hub = size.height * 0.30f
            val full = size.height * 0.95f
            // The same length of tape covers the same area, whichever reel it is on.
            fun wound(share: Float) = sqrt(hub * hub + share * (full * full - hub * hub))
            drawCircle(TAPE, wound(1f - progress.floatValue), left)
            drawCircle(TAPE, wound(progress.floatValue), right)
            listOf(left, right).forEach { centre ->
                drawCircle(Color.White, hub, centre)
                drawCircle(edge, hub * 0.72f, centre)
                rotate(turning.floatValue * -360f, centre) {
                    repeat(6) { tooth ->
                        rotate(tooth * 60f, centre) {
                            drawLine(
                                Color.White,
                                Offset(centre.x, centre.y - hub * 0.75f),
                                Offset(centre.x, centre.y - hub * 0.42f),
                                strokeWidth = hub * 0.16f,
                            )
                        }
                    }
                }
            }
        }
    }
}
