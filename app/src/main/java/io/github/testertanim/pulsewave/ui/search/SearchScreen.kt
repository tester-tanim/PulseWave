package io.github.testertanim.pulsewave.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.AlbumCard
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.Loaded
import io.github.testertanim.pulsewave.ui.common.MenuTarget
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.common.SectionTitle
import io.github.testertanim.pulsewave.ui.common.SongRow
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.GateActions
import io.github.testertanim.pulsewave.ui.library.LibraryGate
import io.github.testertanim.pulsewave.ui.library.LibraryState

/** Everything that can be done on the search screen. */
data class SearchActions(
    val search: (String) -> Unit,
    val play: (List<Song>, Int) -> Unit,
    val openAlbum: (String) -> Unit,
    val openArtist: (String) -> Unit,
    val retry: () -> Unit,
    val gate: GateActions,
    val more: (MenuTarget) -> Unit,
)

@Composable
fun SearchScreen(
    access: Access,
    state: LibraryState,
    results: Content<SearchResults>,
    currentSong: SongId?,
    actions: SearchActions,
) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    // Also restores the search after Android has restarted the app.
    LaunchedEffect(field.text) { actions.search(field.text) }

    Scaffold(
        topBar = {
            if (access == Access.Granted && state is LibraryState.Ready) {
                SearchField(field) { field = it }
            }
        },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        LibraryGate(access, state, actions.gate, content) {
            if (field.text.isBlank()) {
                Message(stringResource(R.string.search_start), content)
            } else {
                Loaded(results, actions.retry, content) { found ->
                    if (found.isEmpty) {
                        Message(stringResource(R.string.search_nothing, found.query), content)
                    } else {
                        Results(found, currentSong, actions, content.imePadding())
                    }
                }
            }
        }
    }
}

@Composable
private fun Results(
    found: SearchResults,
    currentSong: SongId?,
    actions: SearchActions,
    modifier: Modifier,
) {
    LazyColumn(modifier) {
        if (found.artists.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.tab_artists)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(found.artists, key = { it.id }) { artist ->
                        AssistChip(
                            onClick = { actions.openArtist(artist.id) },
                            label = { Text(artist.name) },
                        )
                    }
                }
            }
        }
        if (found.albums.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.tab_albums)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(found.albums, key = { it.id }) { album ->
                        AlbumCard(album, { actions.openAlbum(album.id) }, Modifier.width(144.dp))
                    }
                }
            }
        }
        if (found.songs.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.tab_songs)) }
            itemsIndexed(found.songs, key = { _, song -> song.id.value }) { index, song ->
                SongRow(
                    song,
                    isCurrent = song.id == currentSong,
                    onClick = { actions.play(found.songs, index) },
                    onMore = { actions.more(MenuTarget(song.title, listOf(song))) },
                )
            }
        }
    }
}

@Composable
private fun SearchField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Ready to type on a fresh visit, but no keyboard when coming back to results.
    LaunchedEffect(Unit) { if (value.text.isEmpty()) focus.requestFocus() }

    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = {
            if (value.text.isNotEmpty()) {
                IconButton(onClick = { onChange(TextFieldValue()) }) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.search_clear),
                    )
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .focusRequester(focus),
    )
}
