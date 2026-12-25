package io.github.testertanim.pulsewave.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.ui.player.CoverArt
import io.github.testertanim.pulsewave.ui.player.formatDuration

/**
 * A song in a list. With [numbered] it shows its place on the album instead of the cover.
 * With [onMore] it has a button that opens its menu.
 */
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    numbered: Boolean = false,
    onMore: (() -> Unit)? = null,
) {
    val nowPlaying = stringResource(R.string.now_playing)
    val artist = song.artist ?: stringResource(R.string.unknown_artist)
    ListItem(
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics { if (isCurrent) stateDescription = nowPlaying },
        leadingContent = {
            if (numbered) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Text(song.trackNo?.toString().orEmpty())
                }
            } else {
                CoverArt(song.coverUri, Modifier.size(48.dp))
            }
        },
        headlineContent = {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = titleColor(isCurrent))
        },
        supportingContent = { Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDuration(song.durationMs))
                if (onMore != null) MoreButton(song.title, onMore)
            }
        },
    )
}

/** Opens the menu of the thing called [name]. */
@Composable
fun MoreButton(name: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painterResource(R.drawable.ic_more),
            contentDescription = stringResource(R.string.more_for, name),
        )
    }
}

/** A cover with two lines under it, for rows and grids. */
@Composable
fun CoverCard(
    coverUri: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
) {
    val nowPlaying = stringResource(R.string.now_playing)
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { if (isCurrent) stateDescription = nowPlaying }
            .padding(8.dp),
    ) {
        CoverArt(
            coverUri,
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Text(
            title,
            modifier = Modifier.padding(top = 8.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = titleColor(isCurrent),
        )
        Text(
            subtitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AlbumCard(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier) =
    CoverCard(album.coverUri, album.title, albumArtist(album), onClick, modifier)

@Composable
fun albumArtist(album: Album): String = album.artist ?: stringResource(
    if (album.variousArtists) R.string.various_artists else R.string.unknown_artist,
)

/** The name of a part of a screen. TalkBack can jump between these. */
@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun titleColor(isCurrent: Boolean): Color =
    if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
