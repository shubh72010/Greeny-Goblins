// Ported from BitChord for Wear OS (https://github.com/kushagrasinghx/BitChord) — GPL-3.0.
// Row cells in their grouped-cell style, over JusPlayer's shared UI models.
package moe.rukamori.archivetune.ui.wear.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.artworkAt
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.theme.Secondary
import moe.rukamori.archivetune.ui.wear.theme.WearType

/** A song row: 34dp cover, title over artist — the Up Next cell, pointed at a song. */
@Composable
fun SongCell(song: Song, onMenu: (() -> Unit)? = null, onClick: () -> Unit) {
    Cell(onClick = onClick) {
        CoverArt(song.thumbnailUrl)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = WearType.row,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.durationText ?: song.albumName).joinToString(" • "),
                style = WearType.rowSub,
                color = Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMenu != null) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onMenu() },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "⋮", style = WearType.row, color = Secondary, maxLines = 1)
            }
        }
    }
}

/** An album/playlist/artist row, opened into its detail page. */
@Composable
fun BrowseCell(
    title: String,
    subtitle: String?,
    thumbnailUrl: String?,
    onClick: () -> Unit,
) {
    Cell(onClick = onClick) {
        CoverArt(thumbnailUrl)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = WearType.row,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = WearType.rowSub,
                    color = Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CoverArt(url: String?) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Color.White.copy(alpha = 0.10f)),
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url.artworkAt(96),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
