package io.github.testertanim.pulsewave.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.EQUALISER_BANDS
import io.github.testertanim.pulsewave.core.model.LARGEST_BAND_DB
import io.github.testertanim.pulsewave.core.model.LARGEST_BASS_DB
import io.github.testertanim.pulsewave.core.model.LONGEST_CROSSFADE_SECONDS
import io.github.testertanim.pulsewave.core.model.ReplayGainMode
import io.github.testertanim.pulsewave.core.model.Sound
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import kotlin.math.roundToInt

/** Settings for the ten bands to start from. */
private enum class Preset(val label: Int, vararg val bands: Int) {
    Flat(R.string.sound_preset_flat, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    Bass(R.string.sound_preset_bass, 5, 5, 4, 2, 0, 0, 0, 0, 0, 0),
    Treble(R.string.sound_preset_treble, 0, 0, 0, 0, 0, 1, 2, 4, 5, 5),
    Voice(R.string.sound_preset_voice, -4, -3, -1, 1, 3, 4, 4, 2, 0, -1),
    Lively(R.string.sound_preset_lively, 4, 3, 1, 0, -1, -1, 0, 2, 3, 4),
    ;

    val decibels = bands.map { it.toFloat() }
}

@Composable
fun SoundScreen(
    sound: Sound?,
    snackbar: SnackbarHostState,
    onChange: (Sound) -> Unit,
    onBack: () -> Unit,
) {
    Page(stringResource(R.string.sound_title), onBack, snackbar) { padding ->
        if (sound == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Page
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(bottom = 16.dp),
        ) {
            Equaliser(sound, onChange)

            Heading(R.string.sound_bass)
            LabelledSlider(
                name = stringResource(R.string.sound_bass),
                value = sound.bassBoost,
                range = 0f..LARGEST_BASS_DB,
                shown = if (sound.bassBoost == 0f) {
                    stringResource(R.string.sound_off)
                } else {
                    decibels(sound.bassBoost)
                },
                onChange = { onChange(sound.copy(bassBoost = it)) },
            )

            Heading(R.string.sound_crossfade)
            Detail(R.string.sound_crossfade_detail)
            LabelledSlider(
                name = stringResource(R.string.sound_crossfade),
                value = sound.crossfadeSeconds.toFloat(),
                range = 0f..LONGEST_CROSSFADE_SECONDS.toFloat(),
                shown = if (sound.crossfadeSeconds == 0) {
                    stringResource(R.string.sound_off)
                } else {
                    pluralStringResource(
                        R.plurals.sound_seconds,
                        sound.crossfadeSeconds,
                        sound.crossfadeSeconds,
                    )
                },
                onChange = { onChange(sound.copy(crossfadeSeconds = it.roundToInt())) },
            )

            Heading(R.string.sound_level)
            Detail(R.string.sound_level_detail)
            ReplayGainMode.entries.forEach { mode ->
                ListItem(
                    headlineContent = { Text(stringResource(mode.label())) },
                    leadingContent = {
                        RadioButton(selected = mode == sound.replayGain, onClick = null)
                    },
                    modifier = Modifier.selectable(
                        selected = mode == sound.replayGain,
                        role = Role.RadioButton,
                    ) { onChange(sound.copy(replayGain = mode)) },
                )
            }
        }
    }
}

@Composable
private fun Equaliser(sound: Sound, onChange: (Sound) -> Unit) {
    Choice(
        R.string.sound_equaliser,
        stringResource(R.string.sound_equaliser_detail),
        sound.equaliserOn,
    ) { onChange(sound.copy(equaliserOn = it)) }
    if (!sound.equaliserOn) return
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Preset.entries.forEach { preset ->
            FilterChip(
                selected = sound.bands == preset.decibels,
                onClick = { onChange(sound.copy(bands = preset.decibels)) },
                label = { Text(stringResource(preset.label)) },
            )
        }
    }
    EQUALISER_BANDS.forEachIndexed { band, hertz ->
        LabelledSlider(
            name = frequency(hertz),
            value = sound.bands[band],
            range = -LARGEST_BAND_DB..LARGEST_BAND_DB,
            shown = decibels(sound.bands[band]),
            onChange = { value ->
                onChange(
                    sound.copy(bands = sound.bands.toMutableList().also { it[band] = value }),
                )
            },
            showName = true,
        )
    }
}

/** A slider that stops at whole numbers, with its value beside it. */
@Composable
private fun LabelledSlider(
    name: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    shown: String,
    onChange: (Float) -> Unit,
    showName: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showName) Text(name, Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = value,
            // Rounded here rather than with steps, whose dots would cover the track.
            onValueChange = { moved ->
                val whole = moved.roundToInt().toFloat()
                if (whole != value) onChange(whole)
            },
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = name
                    stateDescription = shown
                },
        )
        Text(
            shown,
            Modifier.widthIn(min = 64.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun Detail(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun frequency(hertz: Int): String {
    val numbers = NumberFormat.getIntegerInstance()
    return if (hertz < 1_000) {
        stringResource(R.string.sound_hertz, numbers.format(hertz))
    } else {
        stringResource(R.string.sound_kilohertz, numbers.format(hertz / 1_000))
    }
}

/** With a sign, so that up and down cannot be mixed up. */
@Composable
private fun decibels(value: Float): String {
    val format = DecimalFormat("+0;−0", DecimalFormatSymbols.getInstance())
    val whole = value.roundToInt()
    return stringResource(
        R.string.sound_decibels,
        if (whole == 0) NumberFormat.getIntegerInstance().format(0) else format.format(whole),
    )
}

private fun ReplayGainMode.label() = when (this) {
    ReplayGainMode.Off -> R.string.sound_level_off
    ReplayGainMode.Song -> R.string.sound_level_song
    ReplayGainMode.Album -> R.string.sound_level_album
}
