package io.github.testertanim.pulsewave.ui.player

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.playback.SleepRequest
import io.github.testertanim.pulsewave.playback.SleepTimer
import java.text.NumberFormat
import kotlinx.coroutines.delay

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
private val SLEEP_MINUTES = listOf(15, 30, 45, 60)

/** `1×` or `1.25×`, with the digits of the device's language. */
@Composable
internal fun speedLabel(speed: Float): String = stringResource(
    R.string.speed_value,
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }.format(speed),
)

@Composable
internal fun SpeedSheet(speed: Float, onChoose: (Float) -> Unit, onDismiss: () -> Unit) {
    Sheet(stringResource(R.string.speed), onDismiss) {
        SPEEDS.forEach { offered ->
            Option(speedLabel(offered), chosen = offered == speed) {
                onChoose(offered)
                onDismiss()
            }
        }
    }
}

@Composable
internal fun SleepSheet(
    timer: SleepTimer?,
    onChoose: (SleepRequest?) -> Unit,
    onDismiss: () -> Unit,
) {
    fun choose(request: SleepRequest?) {
        onChoose(request)
        onDismiss()
    }
    Sheet(stringResource(R.string.sleep_timer), onDismiss) {
        if (timer is SleepTimer.At) TimeLeft(timer)
        if (timer != null) {
            Option(stringResource(R.string.sleep_off), chosen = false) { choose(null) }
        }
        SLEEP_MINUTES.forEach { minutes ->
            Option(
                pluralStringResource(R.plurals.sleep_minutes, minutes, minutes),
                chosen = false,
            ) {
                choose(SleepRequest.After(minutes))
            }
        }
        Option(stringResource(R.string.sleep_end_of_song), chosen = timer == SleepTimer.EndOfSong) {
            choose(SleepRequest.EndOfSong)
        }
    }
}

@Composable
private fun TimeLeft(timer: SleepTimer.At) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(timer) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    Text(
        stringResource(
            R.string.sleep_time_left,
            formatDuration((timer.endsAtMs - now).coerceAtLeast(0)),
        ),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Half open, the lower choices would sit off the screen.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            content()
        }
    }
}

@Composable
internal fun Option(text: String, chosen: Boolean, onChoose: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { RadioButton(selected = chosen, onClick = null) },
        modifier = Modifier.selectable(selected = chosen, role = Role.RadioButton, onClick = onChoose),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
