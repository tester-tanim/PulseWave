package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.crash.CrashLog
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashLogTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private var time = 0L

    private fun log(folder: File = File(temporary.root, "crashes")) =
        CrashLog(folder, about = { "PulseWave test" }, nowMs = { ++time })

    @Test
    fun aReportSaysWhereItHappenedAndWhy() {
        val log = log()

        log.record("main", IllegalStateException("broken"))

        val report = log.reports().single()
        assertEquals(1L, report.timeMs)
        assertTrue(report.text.startsWith("PulseWave test\nThread: main\n"))
        assertTrue("IllegalStateException: broken" in report.text)
    }

    @Test
    fun theNewestTenAreKeptNewestFirst() {
        val log = log()

        repeat(12) { log.record("main", RuntimeException()) }

        assertEquals((12L downTo 3L).toList(), log.reports().map { it.timeMs })
    }

    @Test
    fun clearingRemovesEveryReport() {
        val log = log()
        log.record("main", RuntimeException())

        log.clear()

        assertTrue(log.reports().isEmpty())
    }

    @Test
    fun aFolderThatCannotBeWrittenDoesNotThrow() {
        val notAFolder = temporary.newFile()

        log(notAFolder).record("main", RuntimeException())
    }

    @Test
    fun anUncaughtExceptionIsRecordedAndThenHandledAsBefore() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        try {
            var handedOn: Throwable? = null
            Thread.setDefaultUncaughtExceptionHandler { _, error -> handedOn = error }
            val log = log()
            log.install()
            val error = RuntimeException("loose")

            Thread.getDefaultUncaughtExceptionHandler()!!
                .uncaughtException(Thread.currentThread(), error)

            assertEquals(error, handedOn)
            assertTrue("loose" in log.reports().single().text)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }
}
