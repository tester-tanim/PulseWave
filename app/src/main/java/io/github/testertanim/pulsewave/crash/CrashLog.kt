package io.github.testertanim.pulsewave.crash

import android.content.Context
import android.os.Build
import android.util.Log
import io.github.testertanim.pulsewave.BuildConfig
import java.io.File
import java.io.IOException

private const val KEPT = 10
private const val PREFIX = "crash-"
private const val SUFFIX = ".txt"

/** One time the app stopped by itself. */
data class CrashReport(val timeMs: Long, val text: String)

/**
 * Writes down why the app crashed, in its own storage. Nothing is sent anywhere; the listener
 * can read the reports and choose to share one.
 */
class CrashLog(
    private val folder: File,
    /** The app and device, which head every report. */
    private val about: () -> String,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    /**
     * Records every crash, then lets Android handle it as before. Writing happens on the
     * crashing thread, since the process ends straight afterwards.
     */
    fun install() {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(thread.name, error)
            next?.uncaughtException(thread, error)
        }
    }

    fun record(thread: String, error: Throwable) {
        try {
            folder.mkdirs()
            val time = nowMs()
            File(folder, "$PREFIX$time$SUFFIX")
                .writeText("${about()}\nThread: $thread\n\n${error.stackTraceToString()}")
            files().drop(KEPT).forEach { it.delete() }
        } catch (failure: IOException) {
            // Throwing here would hide the crash being recorded.
            Log.e("PulseWave", "Could not record a crash", failure)
        }
    }

    /** The newest first. Throws if a report cannot be read. */
    fun reports(): List<CrashReport> = files().map { file ->
        CrashReport(timeOf(file), file.readText())
    }

    fun clear() {
        files().forEach { it.delete() }
    }

    private fun files(): List<File> = folder.listFiles()
        .orEmpty()
        .filter { it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
        .sortedByDescending(::timeOf)

    private fun timeOf(file: File) =
        file.name.removePrefix(PREFIX).removeSuffix(SUFFIX).toLongOrNull() ?: 0

    companion object {
        fun of(context: Context) = CrashLog(
            folder = File(context.filesDir, "crashes"),
            about = {
                "PulseWave ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                    "${Build.MANUFACTURER} ${Build.MODEL}"
            },
        )
    }
}
