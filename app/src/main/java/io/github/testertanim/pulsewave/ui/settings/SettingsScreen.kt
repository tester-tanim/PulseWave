package io.github.testertanim.pulsewave.ui.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.ThemeChoice

data class SettingsActions(
    val back: () -> Unit,
    val setTheme: (ThemeChoice) -> Unit,
    val setWallpaperColours: (Boolean) -> Unit,
    val setCheckForUpdates: (Boolean) -> Unit,
    val setOnlineLyrics: (Boolean) -> Unit,
    val setAndroidAuto: (Boolean) -> Unit,
    val openJellyfin: () -> Unit,
    /** Null when this build does not offer it. */
    val openLastFm: (() -> Unit)?,
    val openFolders: () -> Unit,
    val openSound: () -> Unit,
    val openBackup: () -> Unit,
    val openBattery: () -> Unit,
    val openUpdate: () -> Unit,
    val openCrashes: () -> Unit,
    val openAbout: () -> Unit,
)

@Composable
fun SettingsScreen(
    appearance: Appearance,
    checkForUpdates: Boolean,
    onlineLyrics: Boolean,
    androidAuto: Boolean,
    snackbar: SnackbarHostState,
    actions: SettingsActions,
) {
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.settings), actions.back, snackbar) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding),
        ) {
            Heading(R.string.settings_look)
            Entry(R.string.theme, stringResource(appearance.theme.label())) { choosingTheme = true }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Choice(
                    R.string.wallpaper_colours,
                    stringResource(R.string.wallpaper_colours_detail),
                    appearance.wallpaperColours,
                    actions.setWallpaperColours,
                )
            }

            Heading(R.string.settings_music)
            Entry(R.string.folders_title, stringResource(R.string.folders_detail), actions.openFolders)
            Entry(R.string.sound_title, stringResource(R.string.sound_detail), actions.openSound)
            Choice(
                R.string.lyrics_online,
                stringResource(R.string.lyrics_online_detail),
                onlineLyrics,
                actions.setOnlineLyrics,
            )
            Entry(R.string.battery_title, stringResource(R.string.battery_detail), actions.openBattery)
            Entry(R.string.backup_title, stringResource(R.string.backup_detail), actions.openBackup)

            Heading(R.string.settings_services)
            Entry(
                R.string.jellyfin,
                stringResource(R.string.jellyfin_detail),
                actions.openJellyfin,
            )
            actions.openLastFm?.let {
                Entry(R.string.lastfm, stringResource(R.string.lastfm_detail), it)
            }
            Choice(
                R.string.android_auto,
                stringResource(R.string.android_auto_detail),
                androidAuto,
                actions.setAndroidAuto,
            )

            Heading(R.string.settings_updates)
            Entry(R.string.update_check, null, actions.openUpdate)
            Choice(
                R.string.update_automatic,
                stringResource(R.string.update_automatic_detail),
                checkForUpdates,
                actions.setCheckForUpdates,
            )

            Heading(R.string.settings_help)
            Entry(R.string.crash_title, stringResource(R.string.crash_detail), actions.openCrashes)
            Entry(R.string.about_title, null, actions.openAbout)
        }
    }

    if (choosingTheme) {
        ThemeDialog(
            chosen = appearance.theme,
            onChoose = {
                actions.setTheme(it)
                choosingTheme = false
            },
            onDismiss = { choosingTheme = false },
        )
    }
}

private fun ThemeChoice.label() = when (this) {
    ThemeChoice.System -> R.string.theme_system
    ThemeChoice.Light -> R.string.theme_light
    ThemeChoice.Dark -> R.string.theme_dark
}

@Composable
internal fun Heading(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Entry(title: Int, detail: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = detail?.let { { Text(it) } },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** A switch whose whole row can be tapped. */
@Composable
internal fun Choice(title: Int, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(detail) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = on, role = Role.Switch, onValueChange = onChange),
    )
}

@Composable
private fun ThemeDialog(
    chosen: ThemeChoice,
    onChoose: (ThemeChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ThemeChoice.entries.forEach { theme ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = theme == chosen, role = Role.RadioButton) {
                                onChoose(theme)
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = theme == chosen, onClick = null)
                        Text(stringResource(theme.label()), Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
