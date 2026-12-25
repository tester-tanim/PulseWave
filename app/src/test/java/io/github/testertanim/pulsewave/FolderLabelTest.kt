package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.ui.folders.folderLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderLabelTest {

    @Test
    fun `folder paths are put into words`() {
        fun label(path: String) = folderLabel(path, "Internal storage") { "SD card $it" }

        assertEquals("Internal storage/Music", label("/storage/emulated/0/Music"))
        assertEquals("SD card 12AB-34CD/Songs/Old", label("/storage/12AB-34CD/Songs/Old"))
        assertEquals("/data/music", label("/data/music"))
    }
}
