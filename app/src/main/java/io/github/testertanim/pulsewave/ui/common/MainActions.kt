package io.github.testertanim.pulsewave.ui.common

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.testertanim.pulsewave.R

/** The buttons at the top of the home and library screens. */
@Composable
fun MainActions(onOpenFolders: () -> Unit, onOpenSettings: () -> Unit) {
    IconButton(onClick = onOpenFolders) {
        Icon(
            painterResource(R.drawable.ic_folder),
            contentDescription = stringResource(R.string.folders_title),
        )
    }
    IconButton(onClick = onOpenSettings) {
        Icon(
            painterResource(R.drawable.ic_settings),
            contentDescription = stringResource(R.string.settings),
        )
    }
}
