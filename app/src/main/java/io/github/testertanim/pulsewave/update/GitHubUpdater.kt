package io.github.testertanim.pulsewave.update

import android.content.Context
import io.github.testertanim.pulsewave.core.model.Version
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val LATEST_RELEASE =
    "https://api.github.com/repos/tester-tanim/PulseWave/releases/latest"

/** Far more than the app will ever be; anything bigger is not it. */
private const val LARGEST_APK_BYTES = 200L * 1024 * 1024

/** Opens an address for reading. Throws [FileNotFoundException] if there is nothing there. */
fun interface Download {
    fun open(url: String): InputStream
}

/** Plain HTTPS. It sends no information about the listener or their music. */
class HttpsDownload : Download {
    override fun open(url: String): InputStream {
        if (!url.startsWith("https://")) throw IOException("Not a secure address")
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "PulseWave")
        return when (val status = connection.responseCode) {
            HttpURLConnection.HTTP_OK -> connection.inputStream
            HttpURLConnection.HTTP_NOT_FOUND -> throw FileNotFoundException(url)
            else -> throw UpdateFailure(UpdateProblem.Server, "GitHub answered $status")
        }
    }
}

/** Updates come from the releases of the app's GitHub repository. */
class GitHubUpdater(
    private val context: Context,
    private val currentVersion: String,
    private val source: Download = HttpsDownload(),
    private val installed: () -> AppIdentity = { installedIdentity(context) },
) : Updater {

    override suspend fun newerRelease(): Release? = withContext(Dispatchers.IO) {
        val answer = try {
            source.open(LATEST_RELEASE).use { it.readBytes().decodeToString() }
        } catch (error: FileNotFoundException) {
            // Nothing has been released yet.
            return@withContext null
        } catch (error: IOException) {
            throw UpdateFailure(UpdateProblem.Network, "Could not reach GitHub", error)
        }
        val release = parseRelease(answer)
        val current = requireNotNull(Version.parse(currentVersion))
        release.takeIf { it.version > current }
    }

    override suspend fun download(release: Release, progress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            if (release.sizeBytes !in 1..LARGEST_APK_BYTES) {
                throw UpdateFailure(UpdateProblem.BadRelease, "Size ${release.sizeBytes}")
            }
            // Only one download is kept, and the cache may be cleared by Android at any time.
            val folder = File(context.cacheDir, "updates")
            folder.deleteRecursively()
            folder.mkdirs()
            val file = File(folder, "PulseWave-${release.version}.apk")
            var checked = false
            try {
                fetch(release, file, progress)
                val candidate = fileIdentity(context, file)
                    ?: throw UpdateFailure(UpdateProblem.Damaged, "Not an app")
                checkUpgrade(installed(), candidate)
                checked = true
                file
            } finally {
                // Nothing that failed a check, or was cut short, is left behind.
                if (!checked) file.delete()
            }
        }

    /** Saves the file, and throws unless it is exactly the one that was published. */
    private suspend fun fetch(release: Release, file: File, progress: (Float) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        var received = 0L
        network { source.open(release.apkUrl) }.use { input ->
            storage { file.outputStream() }.use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = network { input.read(buffer) }
                    if (read < 0) break
                    received += read
                    if (received > release.sizeBytes) break
                    storage { output.write(buffer, 0, read) }
                    digest.update(buffer, 0, read)
                    progress(received.toFloat() / release.sizeBytes)
                }
            }
        }
        if (received != release.sizeBytes || digest.digest().toHex() != release.sha256) {
            throw UpdateFailure(UpdateProblem.Damaged, "Not the published file")
        }
    }

    private inline fun <T> network(action: () -> T): T = try {
        action()
    } catch (error: IOException) {
        throw UpdateFailure(UpdateProblem.Network, "The download broke off", error)
    }

    private inline fun <T> storage(action: () -> T): T = try {
        action()
    } catch (error: IOException) {
        throw UpdateFailure(UpdateProblem.Storage, "Could not save the download", error)
    }
}
