package io.github.testertanim.pulsewave.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Sorting

/** A button that opens the ways a list can be ordered. [options] pair each with its name. */
@Composable
fun <T : Enum<T>> SortMenu(
    options: List<Pair<T, Int>>,
    sorting: Sorting<T>,
    onChange: (Sorting<T>) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_sort), contentDescription = stringResource(R.string.sort))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (option, name) ->
                Choice(stringResource(name), chosen = option == sorting.by) {
                    open = false
                    // A new order starts the usual way round.
                    if (option != sorting.by) onChange(Sorting(option))
                }
            }
            HorizontalDivider()
            Choice(stringResource(R.string.sort_reverse), chosen = sorting.reversed) {
                open = false
                onChange(sorting.copy(reversed = !sorting.reversed))
            }
        }
    }
}

@Composable
private fun Choice(name: String, chosen: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(name) },
        onClick = onClick,
        leadingIcon = {
            if (chosen) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            } else {
                Box(Modifier.size(24.dp))
            }
        },
        modifier = Modifier.semantics { selected = chosen },
    )
}
