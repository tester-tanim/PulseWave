package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.update.AppIdentity
import io.github.testertanim.pulsewave.update.UpdateFailure
import io.github.testertanim.pulsewave.update.UpdateProblem
import io.github.testertanim.pulsewave.update.checkUpgrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UpgradeCheckTest {

    private val installed = AppIdentity("app", 5, setOf("ours"))

    private fun refusal(candidate: AppIdentity): UpdateProblem =
        assertThrows(UpdateFailure::class.java) { checkUpgrade(installed, candidate) }.problem

    @Test
    fun aNewerBuildFromTheSameSignerIsAllowed() {
        checkUpgrade(installed, installed.copy(versionCode = 6))
    }

    @Test
    fun anotherAppIsRefused() {
        assertEquals(
            UpdateProblem.NotOurs,
            refusal(installed.copy(packageName = "other", versionCode = 6)),
        )
    }

    @Test
    fun anotherOrNoSignerIsRefused() {
        for (signers in listOf(setOf("theirs"), setOf("ours", "theirs"), emptySet())) {
            assertEquals(
                UpdateProblem.NotOurs,
                refusal(installed.copy(versionCode = 6, signers = signers)),
            )
        }
    }

    @Test
    fun theSameOrAnOlderVersionIsRefused() {
        assertEquals(UpdateProblem.NotNewer, refusal(installed))
        assertEquals(UpdateProblem.NotNewer, refusal(installed.copy(versionCode = 4)))
    }
}
