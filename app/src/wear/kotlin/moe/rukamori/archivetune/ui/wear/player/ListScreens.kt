// Ported from BitChord for Wear OS (https://github.com/kushagrasinghx/BitChord) — GPL-3.0.
package moe.rukamori.archivetune.ui.wear.player
import moe.rukamori.archivetune.ui.wear.theme.*

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.media3.common.Player
import androidx.wear.compose.material3.Text
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.wear.data.NowPlaying
import moe.rukamori.archivetune.ui.wear.data.Queue
import moe.rukamori.archivetune.ui.wear.data.QueueRow

/** Up Next, straight from the local queue. */
@Composable
fun QueueScreen(
    queue: Queue?,
    playingId: String?,
    onRequest: () -> Unit,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit = {},
) {
    LaunchedEffect(playingId) { onRequest() }
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    val live = queue?.takeIf { playingId == null || it.mediaId == playingId } ?: queue

    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header(stringResource(R.string.up_next)) }
            when {
                live == null -> item(key = "loading") { Hint(stringResource(R.string.loading)) }
                live.rows.isEmpty() -> item(key = "empty") { Hint(stringResource(R.string.queue_empty)) }
                else -> items(live.rows, key = { it.index }) { row ->
                    QueueCell(
                        row = row,
                        isCurrent = row.index == live.currentIndex,
                        isPast = row.index < live.currentIndex,
                        onClick = { onPlay(row.index) },
                        onRemove = { onRemove(row.index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueCell(
    row: QueueRow,
    isCurrent: Boolean,
    isPast: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit = {},
) {
    Cell(onClick = onClick, dimmed = isPast) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            row.art?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (isCurrent) {
                Text(
                    text = stringResource(R.string.playing_now).uppercase(),
                    style = WearType.caption,
                    color = AccentRed,
                    maxLines = 1,
                )
            }
            Text(
                text = row.title,
                style = WearType.row,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.artist,
                style = WearType.rowSub,
                color = Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!isCurrent) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "✕", style = WearType.rowSub, color = Secondary, maxLines = 1)
            }
        }
    }
}

/** Shuffle, repeat and love, with the state each is in, plus the way into the library. */
@Composable
fun MoreScreen(
    np: NowPlaying?,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenPhone: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    onOpenExplore: () -> Unit,
    onOpenSettings: () -> Unit,
    wifiUnavailable: Boolean = false,
    onOpenWifiSettings: () -> Unit = {},
) {
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header(stringResource(R.string.more)) }
            item(key = "browse") { NavCell(label = "Library", onClick = onOpenBrowse) }
            item(key = "search") { NavCell(label = "Search", onClick = onOpenSearch) }
            item(key = "phone") { NavCell(label = "Connect to phone", onClick = onOpenPhone) }
            item(key = "lyrics") { NavCell(label = "Lyrics", onClick = onOpenLyrics) }
            item(key = "sleep-timer") { NavCell(label = "Sleep timer", onClick = onOpenSleepTimer) }
            item(key = "explore") { NavCell(label = "Explore", onClick = onOpenExplore) }
            item(key = "settings") { NavCell(label = "Settings", onClick = onOpenSettings) }
            item(key = "wifi") {
                NavCell(
                    label = if (wifiUnavailable) "Wi-Fi unavailable" else "Wi-Fi settings",
                    onClick = onOpenWifiSettings,
                )
            }
            if (np == null) {
                item(key = "none") { Hint(stringResource(R.string.nothing_playing)) }
                return@ScalingLazyColumn
            }
            item(key = "shuffle") {
                ToggleCell(
                    icon = R.drawable.ic_shuffle,
                    label = stringResource(R.string.shuffle),
                    value = stringResource(if (np.shuffle) R.string.on else R.string.off),
                    active = np.shuffle,
                    onClick = onToggleShuffle,
                )
            }
            item(key = "repeat") {
                ToggleCell(
                    icon = R.drawable.ic_repeat,
                    label = stringResource(R.string.repeat),
                    value = stringResource(
                        when (np.repeatMode) {
                            Player.REPEAT_MODE_ALL -> R.string.repeat_all
                            Player.REPEAT_MODE_ONE -> R.string.repeat_one
                            else -> R.string.repeat_off
                        },
                    ),
                    active = np.repeatMode != Player.REPEAT_MODE_OFF,
                    badge = if (np.repeatMode == Player.REPEAT_MODE_ONE) "1" else null,
                    onClick = onCycleRepeat,
                )
            }
            if (np.canLike) item(key = "love") {
                ToggleCell(
                    icon = if (np.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                    label = stringResource(if (np.liked) R.string.loved else R.string.love),
                    value = null,
                    active = np.liked,
                    activeTint = AccentRed,
                    onClick = onToggleLike,
                )
            }
        }
    }
}

/** A plain navigation row in the grouped-cell style. */
@Composable
internal fun NavCell(label: String, onClick: () -> Unit) {
    Cell(onClick = onClick) {
        Text(
            text = label,
            style = WearType.row,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(text = "›", style = WearType.row, color = Secondary, maxLines = 1)
    }
}

@Composable
internal fun ToggleCell(
    @DrawableRes icon: Int,
    label: String,
    value: String?,
    active: Boolean,
    onClick: () -> Unit,
    activeTint: Color? = null,
    badge: String? = null,
) {
    Cell(onClick = onClick) {
        // On: a filled disc, as the phone's player highlights shuffle and repeat.
        val disc = when {
            !active -> Color.White.copy(alpha = 0.12f)
            activeTint != null -> activeTint.copy(alpha = 0.20f)
            else -> Color.White
        }
        val glyph = when {
            !active -> Color.White
            activeTint != null -> activeTint
            else -> Color.Black
        }
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(disc),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = glyph, modifier = Modifier.size(18.dp))
            if (badge != null) {
                Text(
                    text = badge,
                    style = WearType.caption.copy(fontSize = WearType.caption.fontSize * 0.8f),
                    color = glyph,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = WearType.row,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(text = value, style = WearType.rowSub, color = Secondary, maxLines = 1)
        }
    }
}

/** A grouped cell: the phone's settings rows, rounded for a round screen. */
@Composable
internal fun Cell(
    onClick: () -> Unit,
    dimmed: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (dimmed) 0.5f else 1f }
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, Hairline, RoundedCornerShape(22.dp))
            .background(if (pressed) CellPressed else Cell)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(PaddingValues(horizontal = 12.dp, vertical = 9.dp)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun Header(text: String) {
    Text(
        text = text,
        style = WearType.header,
        color = Color.White,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
internal fun Hint(text: String) {
    Text(
        text = text,
        style = WearType.subtitle,
        color = Secondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    )
}
