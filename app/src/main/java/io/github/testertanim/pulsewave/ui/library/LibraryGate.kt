package io.github.testertanim.pulsewave.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.ui.common.Message

/** What can be done when there is nothing to show yet. */
data class GateActions(
    val allowAccess: () -> Unit,
    val openSettings: () -> Unit,
    val retry: () -> Unit,
    val chooseFolders: () -> Unit,
)

/** Shows [content] once there are songs, and until then why there are none. */
@Composable
fun LibraryGate(
    access: Access,
    state: LibraryState,
    actions: GateActions,
    modifier: Modifier,
    content: @Composable (LibraryState.Ready) -> Unit,
) {
    when {
        access == Access.Needed -> Message(
            text = stringResource(R.string.library_permission_needed),
            modifier = modifier,
            action = stringResource(R.string.library_allow_access),
            onAction = actions.allowAccess,
        )
        access == Access.Blocked -> Message(
            text = stringResource(R.string.library_permission_blocked),
            modifier = modifier,
            action = stringResource(R.string.library_open_settings),
            onAction = actions.openSettings,
        )
        state is LibraryState.Loading -> Column(
            modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            CircularProgressIndicator()
            Text(stringResource(R.string.library_scanning))
        }
        state is LibraryState.Failed -> Message(
            text = stringResource(R.string.library_failed),
            modifier = modifier,
            action = stringResource(R.string.try_again),
            onAction = actions.retry,
        )
        state is LibraryState.Empty -> Message(
            text = stringResource(R.string.library_empty),
            modifier = modifier,
            action = stringResource(R.string.try_again),
            onAction = actions.retry,
        )
        state is LibraryState.AllHidden -> Message(
            text = stringResource(R.string.library_all_hidden),
            modifier = modifier,
            action = stringResource(R.string.folders_choose),
            onAction = actions.chooseFolders,
        )
        state is LibraryState.Ready -> content(state)
    }
}
