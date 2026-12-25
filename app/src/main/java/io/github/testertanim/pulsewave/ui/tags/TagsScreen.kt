package io.github.testertanim.pulsewave.ui.tags

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.SongTags
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.settings.Page
import kotlinx.coroutines.launch

/** The tag editor, with the questions Android asks before a file may be changed. */
@Composable
fun TagsRoute(model: TagsViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val tags by model.tags.collectAsStateWithLifecycle()
    val saving by model.saving.collectAsStateWithLifecycle()
    val leave by rememberUpdatedState(onBack)
    val messages = rememberCoroutineScope()
    val askSystem = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { model.write(allowed = it.resultCode == Activity.RESULT_OK) }
    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { model.write(allowed = it) }

    LaunchedEffect(model) {
        fun say(text: Int) {
            messages.launch { snackbar.showSnackbar(context.getString(text)) }
        }
        model.events.collect { event ->
            when (event) {
                is TagsEvent.AskFor -> when {
                    context.mayChange(event.song) -> model.write(allowed = true)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        val request =
                            MediaStore.createWriteRequest(context.contentResolver, listOf(event.song))
                        askSystem.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }
                    else -> askPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                TagsEvent.Saved -> leave()
                TagsEvent.InUse -> say(R.string.tags_in_use)
                TagsEvent.NotAllowed -> say(R.string.tags_not_allowed)
                TagsEvent.SaveFailed -> say(R.string.tags_save_failed)
            }
        }
    }
    TagsScreen(tags, saving, snackbar, model::edit, model::save, model::load, onBack)
}

private fun Context.mayChange(song: Uri): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        checkUriPermission(
            song,
            Process.myPid(),
            Process.myUid(),
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

@Composable
fun TagsScreen(
    tags: Content<SongTags>,
    saving: Boolean,
    snackbar: SnackbarHostState,
    onEdit: (SongTags) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Page(
        title = stringResource(R.string.tags_edit),
        onBack = onBack,
        snackbar = snackbar,
        actions = {
            if (tags is Content.Ready) {
                TextButton(onClick = onSave, enabled = !saving) {
                    Text(stringResource(R.string.save))
                }
            }
        },
    ) { padding ->
        val space = Modifier
            .fillMaxSize()
            .padding(padding)
            .consumeWindowInsets(padding)
        when (tags) {
            Content.Loading -> Box(space, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            Content.Failed -> Message(
                stringResource(R.string.tags_unreadable),
                space,
                action = stringResource(R.string.try_again),
                onAction = onRetry,
            )
            is Content.Ready -> Fields(tags.value, saving, onEdit, space)
        }
    }
}

@Composable
private fun Fields(
    tags: SongTags,
    saving: Boolean,
    onEdit: (SongTags) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.tags_explanation),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Field(R.string.tags_title, tags.title, saving) { onEdit(tags.copy(title = it)) }
        Field(R.string.tags_artist, tags.artist, saving, hint = R.string.tags_artist_hint) {
            onEdit(tags.copy(artist = it))
        }
        Field(R.string.tags_album, tags.album, saving) { onEdit(tags.copy(album = it)) }
        Field(R.string.tags_album_artist, tags.albumArtist, saving) {
            onEdit(tags.copy(albumArtist = it))
        }
        Field(R.string.tags_genre, tags.genre, saving) { onEdit(tags.copy(genre = it)) }
        Field(R.string.tags_year, tags.year, saving, number = true) { onEdit(tags.copy(year = it)) }
        Field(R.string.tags_track, tags.trackNumber, saving, number = true) {
            onEdit(tags.copy(trackNumber = it))
        }
        Field(R.string.tags_disc, tags.discNumber, saving, number = true) {
            onEdit(tags.copy(discNumber = it))
        }
    }
}

@Composable
private fun Field(
    label: Int,
    value: String,
    saving: Boolean,
    number: Boolean = false,
    hint: Int? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(stringResource(it)) } },
        enabled = !saving,
        singleLine = true,
        keyboardOptions = if (number) {
            KeyboardOptions(keyboardType = KeyboardType.Number)
        } else {
            KeyboardOptions(capitalization = KeyboardCapitalization.Words)
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
