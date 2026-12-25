package io.github.testertanim.pulsewave

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.testertanim.pulsewave.data.MusicFolder
import io.github.testertanim.pulsewave.ui.folders.FoldersScreen
import io.github.testertanim.pulsewave.ui.folders.FoldersState
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FoldersScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aFolderRowSwitchesItsFolder() {
        val changes = mutableListOf<Pair<String, Boolean>>()
        val folders = listOf(
            MusicFolder("/storage/emulated/0/Music", 2, included = true),
            MusicFolder("/storage/emulated/0/Ringtones", 1, included = false),
        )
        compose.setContent {
            PulseWaveTheme {
                FoldersScreen(
                    state = FoldersState.Ready(folders),
                    snackbar = SnackbarHostState(),
                    onBack = {},
                    onSetIncluded = { path, included -> changes += path to included },
                )
            }
        }

        compose.onNodeWithText("Internal storage/Music").assertIsOn().performClick()
        compose.onNodeWithText("Internal storage/Ringtones").assertIsOff().performClick()

        assertEquals(
            listOf(
                "/storage/emulated/0/Music" to false,
                "/storage/emulated/0/Ringtones" to true,
            ),
            changes,
        )
    }
}
