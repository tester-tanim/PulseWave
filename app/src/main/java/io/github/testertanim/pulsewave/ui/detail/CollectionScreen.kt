package io.github.testertanim.pulsewave.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.AlbumCard
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.Loaded
import io.github.testertanim.pulsewave.ui.common.MenuTarget
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.common.MoreButton
import io.github.testertanim.pulsewave.ui.common.SectionTitle
import io.github.testertanim.pulsewave.ui.common.SongRow
import io.github.testertanim.pulsewave.ui.common.albumArtist
import io.github.testertanim.pulsewave.ui.player.CoverArt

/** Everything that can be done on an album, artist or genre page. */
data class CollectionActions(
    val play: (List<Song>, Int) -> Unit,
    val openAlbum: (String) -> Unit,
    val back: () -> Unit,
    val retry: () -> Unit,
    val more: (MenuTarget) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    page: Content<CollectionPage>,
    currentSong: SongId?,
    actions: CollectionActions,
) {
    val title = when (val shown = (page as? Content.Ready)?.value) {
        is CollectionPage.OfAlbum -> shown.contents.album.title
        is CollectionPage.OfArtist -> shown.contents.name
        is CollectionPage.OfGenre -> shown.name
        CollectionPage.Gone, null -> ""
    }
    // Everything on the page, for its menu.
    val all = when (val shown = (page as? Content.Ready)?.value) {
        is CollectionPage.OfAlbum -> shown.contents.songs
        is CollectionPage.OfArtist -> shown.contents.songs
        is CollectionPage.OfGenre -> shown.songs
        CollectionPage.Gone, null -> emptyList()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    if (all.isNotEmpty()) {
                        MoreButton(title) { actions.more(MenuTarget(title, all)) }
                    }
                },
            )
        },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        Loaded(page, actions.retry, content) { shown ->
            when (shown) {
                is CollectionPage.OfAlbum -> Songs(content) {
                    val songs = shown.contents.songs
                    item { AlbumHeader(shown.contents.album) { actions.play(songs, 0) } }
                    songRows(songs, currentSong, actions, numbered = true)
                }
                is CollectionPage.OfArtist -> Songs(content) {
                    val songs = shown.contents.songs
                    item { CountHeader(songs.size) { actions.play(songs, 0) } }
                    val albums = shown.contents.albums
                    if (albums.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.tab_albums)) }
                        item { AlbumStrip(albums, actions.openAlbum) }
                    }
                    item { SectionTitle(stringResource(R.string.tab_songs)) }
                    songRows(songs, currentSong, actions)
                }
                is CollectionPage.OfGenre -> Songs(content) {
                    item { CountHeader(shown.songs.size) { actions.play(shown.songs, 0) } }
                    songRows(shown.songs, currentSong, actions)
                }
                CollectionPage.Gone -> Message(stringResource(R.string.collection_gone), content)
            }
        }
    }
}

@Composable
private fun Songs(modifier: Modifier, content: LazyListScope.() -> Unit) {
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            content = content,
        )
    }
}

private fun LazyListScope.songRows(
    songs: List<Song>,
    currentSong: SongId?,
    actions: CollectionActions,
    numbered: Boolean = false,
) {
    itemsIndexed(songs, key = { _, song -> song.id.value }) { index, song ->
        SongRow(
            song,
            isCurrent = song.id == currentSong,
            onClick = { actions.play(songs, index) },
            numbered = numbered,
            onMore = { actions.more(MenuTarget(song.title, listOf(song))) },
        )
    }
}

@Composable
private fun AlbumHeader(album: Album, onPlayAll: () -> Unit) {
    Header {
        CoverArt(album.coverUri, Modifier.size(200.dp))
        Text(
            album.title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(albumArtist(album), textAlign = TextAlign.Center)
        val count = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)
        Text(
            album.year?.let { stringResource(R.string.album_year_and_count, it, count) } ?: count,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PlayAll(onPlayAll)
    }
}

@Composable
private fun CountHeader(songCount: Int, onPlayAll: () -> Unit) {
    Header {
        Text(pluralStringResource(R.plurals.song_count, songCount, songCount))
        PlayAll(onPlayAll)
    }
}

@Composable
private fun Header(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun PlayAll(onClick: () -> Unit) {
    Button(onClick = onClick) {
        Icon(
            painterResource(R.drawable.ic_play),
            contentDescription = null,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(stringResource(R.string.play_all))
    }
}

@Composable
private fun AlbumStrip(albums: List<Album>, onOpen: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
        items(albums, key = { it.id }) { album ->
            AlbumCard(album, { onOpen(album.id) }, Modifier.width(144.dp))
        }
    }
}
