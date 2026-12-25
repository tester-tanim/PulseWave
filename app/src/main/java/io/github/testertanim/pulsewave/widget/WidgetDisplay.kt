package io.github.testertanim.pulsewave.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.testertanim.pulsewave.MainActivity
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.QueueStore
import io.github.testertanim.pulsewave.playback.NowPlayingDisplay
import io.github.testertanim.pulsewave.playback.Shown
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Widgets are passed between apps, so their pictures must be small. */
private const val COVER_PIXELS = 256

/** Draws the home-screen widgets. */
@Singleton
class WidgetDisplay @Inject constructor(
    @ApplicationContext private val context: Context,
    private val queue: QueueStore,
) : NowPlayingDisplay {

    private val updates = Channel<Shown?>(Channel.CONFLATED)
    private val oneAtATime = Mutex()

    /** What the player last said, once it has said something. */
    @Volatile
    private var latest: Shown? = null

    private var cover: Pair<String, Bitmap?>? = null

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (now in updates) draw(now)
        }
    }

    override fun show(now: Shown?) {
        latest = now
        updates.trySend(now)
    }

    /** Draws new widgets, also when nothing has played since the phone was started. */
    suspend fun redraw() = withContext(Dispatchers.IO) { draw(latest ?: lastSaved()) }

    private suspend fun lastSaved(): Shown? = try {
        val saved = queue.load()
        saved.songs.getOrNull(saved.current)?.let {
            Shown(it.title, it.artist, it.coverUri, isPlaying = false)
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.e("PulseWave", "Could not read the saved queue for the widget", error)
        null
    }

    private suspend fun draw(now: Shown?) = oneAtATime.withLock {
        val manager = AppWidgetManager.getInstance(context) ?: return@withLock
        val widgets = manager.getAppWidgetIds(ComponentName(context, PlayerWidget::class.java))
        if (widgets.isEmpty()) return@withLock
        manager.updateAppWidget(widgets, views(now))
    }

    private fun views(now: Shown?) = RemoteViews(context.packageName, R.layout.player_widget).apply {
        setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        // With nothing to play, the buttons would do nothing.
        val buttons = if (now == null) View.GONE else View.VISIBLE
        setViewVisibility(R.id.widget_buttons, buttons)
        if (now == null) {
            setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
            setTextViewText(R.id.widget_artist, context.getString(R.string.widget_empty))
            setImageViewResource(R.id.widget_cover, R.drawable.widget_no_cover)
            return@apply
        }
        setTextViewText(R.id.widget_title, now.title)
        setTextViewText(R.id.widget_artist, now.artist ?: context.getString(R.string.unknown_artist))
        val picture = now.coverUri?.let(::coverOf)
        if (picture == null) {
            setImageViewResource(R.id.widget_cover, R.drawable.widget_no_cover)
        } else {
            setImageViewBitmap(R.id.widget_cover, picture)
        }
        setImageViewResource(
            R.id.widget_play,
            if (now.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
        )
        setContentDescription(
            R.id.widget_play,
            context.getString(if (now.isPlaying) R.string.pause else R.string.play),
        )
        setOnClickPendingIntent(R.id.widget_previous, button(PlayerWidget.PREVIOUS))
        setOnClickPendingIntent(R.id.widget_play, button(PlayerWidget.PLAY_PAUSE))
        setOnClickPendingIntent(R.id.widget_next, button(PlayerWidget.NEXT))
    }

    private fun button(action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, PlayerWidget::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        PendingIntent.FLAG_IMMUTABLE,
    )

    /** Null if the song has no cover. The last one is kept, as Pause and Play draw it again. */
    private fun coverOf(uri: String): Bitmap? {
        cover?.let { (known, picture) -> if (known == uri) return picture }
        return readCover(Uri.parse(uri)).also { cover = uri to it }
    }

    private fun readCover(uri: Uri): Bitmap? = try {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri)?.use {
            BitmapFactory.decodeStream(it, null, size)
        }
        val shorter = minOf(size.outWidth, size.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = maxOf(1, Integer.highestOneBit(maxOf(1, shorter / COVER_PIXELS)))
        }
        open(uri)
            ?.use { BitmapFactory.decodeStream(it, null, options) }
            ?.let(::square)
    } catch (error: IOException) {
        // The usual answer for a song without a cover.
        Log.d("PulseWave", "No cover for the widget", error)
        null
    } catch (error: SecurityException) {
        Log.w("PulseWave", "The widget may not read the cover", error)
        null
    }

    /** Covers of songs on a server come from there. */
    private fun open(uri: Uri): InputStream? = when (uri.scheme) {
        "http", "https" -> URL(uri.toString()).openConnection().run {
            connectTimeout = 10_000
            readTimeout = 10_000
            getInputStream()
        }
        else -> context.contentResolver.openInputStream(uri)
    }

    private fun square(picture: Bitmap): Bitmap {
        val side = minOf(picture.width, picture.height)
        val middle = Bitmap.createBitmap(
            picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side,
        )
        return Bitmap.createScaledBitmap(middle, COVER_PIXELS, COVER_PIXELS, true)
    }
}
