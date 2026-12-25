package io.github.testertanim.pulsewave

import app.cash.turbine.test
import io.github.testertanim.pulsewave.core.model.Version
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.ThemeChoice
import io.github.testertanim.pulsewave.ui.settings.UpdateState
import io.github.testertanim.pulsewave.ui.settings.UpdateViewModel
import io.github.testertanim.pulsewave.update.Release
import io.github.testertanim.pulsewave.update.UpdateFailure
import io.github.testertanim.pulsewave.update.UpdateProblem
import io.github.testertanim.pulsewave.update.Updater
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {

    private val release = Release(
        Version.parse("1.1.0")!!, "Better", "https://example.invalid/a.apk", 10, "0".repeat(64),
    )

    private inner class FakeUpdater : Updater {
        var looks = 0
        var newer: () -> Release? = { release }
        var fetch: () -> File = { File("a.apk") }
        override suspend fun newerRelease(): Release? {
            looks++
            return newer()
        }
        override suspend fun download(release: Release, progress: (Float) -> Unit) = fetch()
    }

    private class FakeSettings(automatic: Boolean, var last: Long = 0) : AppSettings {
        override val appearance = MutableStateFlow(Appearance())
        override val checkForUpdates = MutableStateFlow(automatic)
        override suspend fun setTheme(theme: ThemeChoice) = Unit
        override suspend fun setWallpaperColours(on: Boolean) = Unit
        override suspend fun setCheckForUpdates(on: Boolean) {
            checkForUpdates.value = on
        }
        override suspend fun lastUpdateCheckMs() = last
        override suspend fun setLastUpdateCheckMs(time: Long) {
            last = time
        }
    }

    private val updater = FakeUpdater()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun nothingGoesOnlineUnlessAsked() {
        val model = UpdateViewModel(updater, FakeSettings(automatic = false))

        assertEquals(0, updater.looks)
        assertEquals(UpdateState.Idle, model.state.value)
    }

    @Test
    fun theAutomaticCheckAnnouncesWhatItFinds() = runTest {
        val settings = FakeSettings(automatic = true)

        val model = UpdateViewModel(updater, settings)

        model.found.test { assertEquals(release.version, awaitItem()) }
        assertEquals(UpdateState.Available(release), model.state.value)
        assertEquals(1, updater.looks)
        assert(settings.last > 0)
    }

    @Test
    fun theAutomaticCheckRunsOnceADay() {
        val anHourAgo = System.currentTimeMillis() - 60 * 60 * 1000

        UpdateViewModel(updater, FakeSettings(automatic = true, last = anHourAgo))

        assertEquals(0, updater.looks)
    }

    @Test
    fun aCheckTimeInTheFutureDoesNotStopTheChecks() {
        val nextYear = System.currentTimeMillis() + 365L * 24 * 60 * 60 * 1000

        UpdateViewModel(updater, FakeSettings(automatic = true, last = nextYear))

        assertEquals(1, updater.looks)
    }

    @Test
    fun checkingSaysWhetherThereIsAnythingNewer() {
        val model = UpdateViewModel(updater, FakeSettings(automatic = false))

        model.check()
        assertEquals(UpdateState.Available(release), model.state.value)

        updater.newer = { null }
        model.check()
        assertEquals(UpdateState.UpToDate, model.state.value)

        updater.newer = { throw UpdateFailure(UpdateProblem.Network, "offline") }
        model.check()
        assertEquals(UpdateState.Failed(UpdateProblem.Network, null), model.state.value)
    }

    @Test
    fun aFailedDownloadCanBeTriedAgain() {
        val model = UpdateViewModel(updater, FakeSettings(automatic = false))
        model.check()
        updater.fetch = { throw UpdateFailure(UpdateProblem.Damaged, "cut short") }

        model.download()
        assertEquals(UpdateState.Failed(UpdateProblem.Damaged, release), model.state.value)

        updater.fetch = { File("good.apk") }
        model.download()
        assertEquals(UpdateState.Downloaded(release, File("good.apk")), model.state.value)
    }
}
