package io.github.testertanim.pulsewave.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CacheBitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

private const val SIDE = 512

/**
 * The pictures for the notification and the lock screen. A song without a cover gets a dark
 * one of ours: some phones, such as Xiaomi's, take the background from the picture, and
 * without one show white words on a pale card.
 */
@OptIn(UnstableApi::class)
internal class CoverLoader(context: Context) : BitmapLoader {

    private val covers = CacheBitmapLoader(
        DataSourceBitmapLoader.Builder(context)
            .setMaximumOutputDimension(1_024)
            .setMakeShared(true)
            .build(),
    )

    private val noCover: Bitmap by lazy(::drawNoCover)

    override fun supportsMimeType(mimeType: String) = covers.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = covers.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = covers.loadBitmap(uri)

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap> {
        val cover = covers.loadBitmapFromMetadata(metadata)
            ?: return Futures.immediateFuture(noCover)
        // Many songs name a cover that turns out not to be there.
        return Futures.catching(
            cover,
            Exception::class.java,
            { noCover },
            MoreExecutors.directExecutor(),
        )
    }

    /** The pulse line on dark purple, as in the app's icon. */
    private fun drawNoCover(): Bitmap {
        val picture = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val line = Path().apply {
            moveTo(0.18f, 0.50f)
            lineTo(0.34f, 0.50f)
            lineTo(0.43f, 0.29f)
            lineTo(0.57f, 0.71f)
            lineTo(0.66f, 0.50f)
            lineTo(0.82f, 0.50f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            // Faint, as Xiaomi writes the title and buttons over it.
            color = Color.rgb(0x5A, 0x35, 0x94)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 0.05f
        }
        Canvas(picture).apply {
            drawColor(Color.rgb(0x31, 0x10, 0x5C))
            scale(SIDE.toFloat(), SIDE.toFloat())
            drawPath(line, paint)
        }
        return picture
    }
}
