package io.github.testertanim.pulsewave

import androidx.test.platform.app.InstrumentationRegistry
import io.github.testertanim.pulsewave.core.model.Version
import io.github.testertanim.pulsewave.update.Download
import io.github.testertanim.pulsewave.update.GitHubUpdater
import io.github.testertanim.pulsewave.update.Release
import io.github.testertanim.pulsewave.update.UpdateFailure
import io.github.testertanim.pulsewave.update.UpdateProblem
import io.github.testertanim.pulsewave.update.installedIdentity
import io.github.testertanim.pulsewave.update.sha256
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val APK_URL = "https://example.invalid/PulseWave.apk"

/** Checks downloads with real APKs: the installed app and the test app. */
class UpdaterTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val ownApk = File(context.applicationInfo.sourceDir)
    private val otherApk = File(instrumentation.context.applicationInfo.sourceDir)

    @Test
    fun aNewerReleaseIsReadFromGitHubsAnswer() {
        val release = newerRelease { answer("v99.0.0").byteInputStream() }!!

        assertEquals(Version.parse("99.0.0"), release.version)
        assertEquals("What changed", release.notes)
        assertEquals(APK_URL, release.apkUrl)
        assertEquals(1234L, release.sizeBytes)
        assertEquals("a".repeat(64), release.sha256)
    }

    @Test
    fun thisVersionOrAnOlderOneIsNotAnUpdate() {
        assertNull(newerRelease { answer("v1.0.0").byteInputStream() })
        assertNull(newerRelease { answer("v0.9.0").byteInputStream() })
    }

    @Test
    fun noReleaseYetIsNotAnError() {
        assertNull(newerRelease { throw FileNotFoundException() })
    }

    @Test
    fun answersThatCannotBeUsedSaySo() {
        assertEquals(UpdateProblem.Network, problemLooking { throw IOException("offline") })
        assertEquals(UpdateProblem.BadRelease, problemLooking { "not json".byteInputStream() })
        assertEquals(
            UpdateProblem.BadRelease,
            problemLooking { answer("v99.0.0", digest = "null").byteInputStream() },
        )
        assertEquals(
            UpdateProblem.BadRelease,
            problemLooking { answer("latest").byteInputStream() },
        )
    }

    @Test
    fun aNewerBuildSignedWithTheSameKeyIsAccepted() {
        var progress = 0f

        val file = runBlocking {
            updater(ownApk, olderThanInstalled = true).download(release(ownApk)) { progress = it }
        }

        assertEquals(sha256(ownApk.readBytes()), sha256(file.readBytes()))
        assertEquals(1f, progress)
    }

    @Test
    fun theVersionAlreadyInstalledIsRefused() {
        assertEquals(
            UpdateProblem.NotNewer,
            problemDownloading(ownApk, release(ownApk), olderThanInstalled = false),
        )
    }

    @Test
    fun anotherAppIsRefused() {
        assertEquals(UpdateProblem.NotOurs, problemDownloading(otherApk, release(otherApk)))
    }

    @Test
    fun aFileThatIsNotThePublishedOneIsRefused() {
        val published = release(ownApk)

        for (wrong in listOf(
            published.copy(sha256 = "0".repeat(64)),
            published.copy(sizeBytes = published.sizeBytes + 1),
            published.copy(sizeBytes = published.sizeBytes - 1),
        )) {
            assertEquals(UpdateProblem.Damaged, problemDownloading(ownApk, wrong))
        }
    }

    @Test
    fun aFileThatIsNotAnAppIsRefused() {
        val text = File(context.cacheDir, "not-an-app").apply { writeText("hello") }

        assertEquals(UpdateProblem.Damaged, problemDownloading(text, release(text)))
    }

    private fun answer(tag: String, digest: String = "\"sha256:${"a".repeat(64)}\"") = """
        {"tag_name": "$tag", "body": " What changed ", "assets": [
            {"name": "notes.txt", "size": 1, "browser_download_url": "x", "digest": null},
            {"name": "PulseWave.apk", "size": 1234, "browser_download_url": "$APK_URL",
             "digest": $digest}
        ]}
    """

    private fun release(apk: File) =
        Release(Version.parse("99.0.0")!!, "", APK_URL, apk.length(), sha256(apk.readBytes()))

    private fun updater(served: File, olderThanInstalled: Boolean) = GitHubUpdater(
        context = context,
        currentVersion = "1.0.0",
        source = { served.inputStream() },
        installed = {
            val real = installedIdentity(context)
            if (olderThanInstalled) real.copy(versionCode = real.versionCode - 1) else real
        },
    )

    private fun newerRelease(source: () -> InputStream) = runBlocking {
        GitHubUpdater(context, "1.0.0", Download { source() }).newerRelease()
    }

    private fun problemLooking(source: () -> InputStream) =
        assertThrows(UpdateFailure::class.java) { newerRelease(source) }.problem

    /** Also checks that nothing is left behind. */
    private fun problemDownloading(
        served: File,
        release: Release,
        olderThanInstalled: Boolean = true,
    ): UpdateProblem {
        val failure = assertThrows(UpdateFailure::class.java) {
            runBlocking { updater(served, olderThanInstalled).download(release) {} }
        }
        assertTrue(File(context.cacheDir, "updates").listFiles().orEmpty().isEmpty())
        return failure.problem
    }
}
