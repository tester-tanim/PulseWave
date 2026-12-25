package io.github.testertanim.pulsewave.ui.player

import android.util.Log
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.NowPlayingLook
import io.github.testertanim.pulsewave.data.Skin
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How Now Playing looks. */
@HiltViewModel
class NowPlayingLookViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {

    /** Null until it is known, so that the wrong skin is never seen. */
    val look: StateFlow<NowPlayingLook?> = settings.nowPlayingLook
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** The choice could not be saved. */
    val saveFailed = failures.receiveAsFlow()

    fun set(look: NowPlayingLook) {
        viewModelScope.launch {
            try {
                settings.setNowPlayingLook(look)
            } catch (error: IOException) {
                Log.e("PulseWave", "Could not save the skin", error)
                failures.send(Unit)
            }
        }
    }
}

@Composable
internal fun LookSheet(
    look: NowPlayingLook,
    onChange: (NowPlayingLook) -> Unit,
    onDismiss: () -> Unit,
) {
    Sheet(stringResource(R.string.skin_title), onDismiss) {
        Skin.entries.forEach { offered ->
            Option(stringResource(offered.label()), chosen = offered == look.skin) {
                onChange(look.copy(skin = offered))
                onDismiss()
            }
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.skin_cover_colours)) },
            supportingContent = { Text(stringResource(R.string.skin_cover_colours_detail)) },
            trailingContent = { Switch(checked = look.coverColours, onCheckedChange = null) },
            modifier = Modifier.toggleable(value = look.coverColours, role = Role.Switch) {
                onChange(look.copy(coverColours = it))
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

private fun Skin.label() = when (this) {
    Skin.Cover -> R.string.skin_cover
    Skin.Vinyl -> R.string.skin_vinyl
    Skin.Cassette -> R.string.skin_cassette
}
