package moe.rukamori.archivetune.ui.tv.player

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.canvas.models.CanvasArtwork
import moe.rukamori.archivetune.constants.HiddenCoverArtSongIdsKey
import moe.rukamori.archivetune.db.entities.FormatEntity
import moe.rukamori.archivetune.db.entities.codecLabel
import moe.rukamori.archivetune.lyrics.LyricsEntry
import moe.rukamori.archivetune.ui.player.CanvasArtworkPlayer
import moe.rukamori.archivetune.ui.player.YouTubeCanvasProvider
import moe.rukamori.archivetune.ui.tv.components.TvActivityIndicator
import moe.rukamori.archivetune.ui.tv.components.TvArtwork
import moe.rukamori.archivetune.ui.tv.components.TvButton
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvRow
import moe.rukamori.archivetune.ui.tv.components.tvClick
import moe.rukamori.archivetune.ui.tv.components.tvInitialFocus
import moe.rukamori.archivetune.ui.tv.components.tvLift
import moe.rukamori.archivetune.ui.tv.components.tvPlatter
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.formatDurationMs
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.ui.tv.theme.TvType
import moe.rukamori.archivetune.utils.BlockedArtwork
import moe.rukamori.archivetune.utils.isSongInSet
import moe.rukamori.archivetune.utils.rememberPreference
import java.util.Locale

data class TvPlaybackPosition(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val advancing: Boolean = false,
    val sampledAtNanos: Long = 0L,
)

@Composable
internal fun TvPlayerStage(
    track: TvTrack,
    position: TvPlaybackPosition,
    lyrics: List<LyricsEntry>,
    lyricsLoading: Boolean,
    showLyrics: Boolean,
    controlsVisible: Boolean,
    isPlaying: Boolean,
    canvasEnabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    var canvas by remember(track.id) { mutableStateOf<CanvasArtwork?>(null) }
    val (hiddenCoverIds, _) = rememberPreference(HiddenCoverArtSongIdsKey, "")
    val isArtworkBlocked = BlockedArtwork.isBlocked(track.id) || isSongInSet(hiddenCoverIds, track.id)

    LaunchedEffect(track.id, canvasEnabled, isArtworkBlocked) {
        canvas = if (canvasEnabled && !isArtworkBlocked) {
            runCatching {
                YouTubeCanvasProvider.resolveForPlayback(
                    mediaId = track.id,
                    songTitleRaw = track.title,
                    artistNameRaw = track.artist,
                    requireVertical = false,
                )
            }.getOrNull()
        } else {
            null
        }
    }

    val side by animateFloatAsState(if (showLyrics) 1f else 0f, tween(520), label = "stageSide")
    val lifted by animateFloatAsState(if (controlsVisible) 1f else 0f, tween(340), label = "stageLifted")

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sideSize = 276.dp
        val sideStart = 51.dp
        val soloSize = 312.dp
        val size = lerp(soloSize, sideSize, side)
        val x = lerp((maxWidth - soloSize) / 2, sideStart, side)
        val soloY = lerp((maxHeight - soloSize) / 2 - 19.dp, (maxHeight - soloSize) / 2 - 48.dp, lifted)
        val y = lerp(soloY, (maxHeight - sideSize) / 2 - 14.dp, side)

        val labelAlpha = ((1f - lifted) * (1f - side * 1.4f)).coerceIn(0f, 1f)
        val underControls by animateFloatAsState(if (showLyrics && controlsVisible) 1f else 0f, tween(300), label = "underControls")

        Column(
            modifier = Modifier
                .padding(start = x, top = y)
                .widthIn(max = size),
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        shadowElevation = 29.dp.toPx()
                        shape = RoundedCornerShape(20.dp)
                        clip = true
                    },
            ) {
                TvArtwork(
                    url = if (isArtworkBlocked) null else track.artworkUrl,
                    px = 720,
                    shape = RectangleShape,
                    modifier = Modifier.fillMaxSize(),
                )
                canvas?.let { artwork ->
                    CanvasArtworkPlayer(
                        canvas = artwork,
                        isPlaying = isPlaying,
                        modifier = Modifier.fillMaxSize(),
                        songId = track.id,
                    )
                }
            }

            if (labelAlpha > 0f) {
                Column(
                    modifier = Modifier
                        .padding(top = 19.dp)
                        .graphicsLayer { alpha = labelAlpha },
                ) {
                    Text(
                        text = track.title,
                        style = TvType.Title.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 10f),
                        ),
                        color = TvGlass.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (track.artist.isNotBlank()) {
                        Text(
                            text = track.artist,
                            style = TvType.Body.copy(fontWeight = FontWeight.W400),
                            color = TvGlass.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (showLyrics || side > 0f) {
            Box(
                modifier = Modifier
                    .padding(start = sideStart + sideSize + 51.dp, end = 38.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        alpha = side
                        compositingStrategy = if (underControls > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                    }
                    .drawWithContent {
                        drawContent()
                        if (underControls > 0f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Black,
                                    0.56f to Color.Black,
                                    0.74f to Color.Black.copy(alpha = 1f - underControls),
                                    1f to Color.Black.copy(alpha = 1f - underControls),
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                TvSyncedLyricsPanel(
                    lines = lyrics,
                    position = position,
                    loading = lyricsLoading,
                    isPlaying = isPlaying,
                    onSeekToLine = onSeek,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun TvSyncedLyricsPanel(
    lines: List<LyricsEntry>,
    position: TvPlaybackPosition,
    loading: Boolean,
    isPlaying: Boolean,
    onSeekToLine: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (loading && lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            TvActivityIndicator()
        }
        return
    }
    if (lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "Lyrics are not available for this track.",
                style = TvType.Callout,
                color = TvGlass.TextSecondary,
            )
        }
        return
    }

    val listState = rememberLazyListState()
    val currentTimeMs = position.positionMs
    val activeIndex = remember(lines, currentTimeMs) {
        val idx = lines.indexOfLast { it.time <= currentTimeMs + 250L }
        if (idx >= 0) idx else 0
    }

    LaunchedEffect(activeIndex, isPlaying) {
        if (activeIndex in lines.indices) {
            runCatching {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(top = 64.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(lines, key = { idx, line -> "${line.time}:$idx" }) { index, line ->
            val isActive = index == activeIndex
            val interaction = remember { MutableInteractionSource() }
            val focused by interaction.collectIsFocusedAsState()
            Text(
                text = line.text.ifBlank { "♪" },
                style = if (isActive || focused) {
                    TvType.Title.copy(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.W700)
                } else {
                    TvType.Headline.copy(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.W500)
                },
                color = when {
                    focused -> Color.White
                    isActive -> Color.White
                    index < activeIndex -> Color.White.copy(alpha = 0.36f)
                    else -> Color.White.copy(alpha = 0.56f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null) {
                        onSeekToLine(line.time)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

private val TransportScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    0.4f to Color.Black.copy(alpha = 0.38f),
    1f to Color.Black.copy(alpha = 0.66f),
)

@Composable
internal fun TvTransport(
    track: TvTrack,
    format: FormatEntity?,
    isPlaying: Boolean,
    isLoading: Boolean,
    position: TvPlaybackPosition,
    durationMs: Long,
    scrubTarget: Long?,
    isLiked: Boolean,
    lyricsAvailable: Boolean,
    lyricsOn: Boolean,
    upNextOpen: Boolean,
    scrubberFocus: FocusRequester,
    onScrub: (Long) -> Unit,
    onSelectOnScrubber: () -> Unit,
    onOpenUpNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleUpNext: () -> Unit,
    onMore: () -> Unit,
    upNext: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(TransportScrim) }
            .padding(start = 45.dp, end = 45.dp, top = 77.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = TvType.Title.copy(fontSize = 19.sp, lineHeight = 24.sp),
                    color = TvGlass.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(track.artist.takeIf { it.isNotBlank() }, track.albumTitle?.takeIf { it.isNotBlank() })
                        .joinToString(" — "),
                    style = TvType.Body.copy(fontWeight = FontWeight.W400, fontSize = 14.sp),
                    color = TvGlass.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TvQualityLine(format = format, modifier = Modifier.padding(top = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                TvTransportButton(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Unfavorite" else "Favorite",
                    onClick = onToggleLike,
                )
                TvTransportButton(
                    icon = Icons.Rounded.FormatQuote,
                    contentDescription = "Lyrics",
                    active = lyricsOn,
                    enabled = lyricsAvailable,
                    onClick = onToggleLyrics,
                )
                TvTransportButton(
                    icon = Icons.Rounded.QueueMusic,
                    contentDescription = "Up Next",
                    active = upNextOpen,
                    onClick = onToggleUpNext,
                )
                TvTransportButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "More",
                    onClick = onMore,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        TvScrubber(
            position = position,
            durationMs = durationMs,
            isPlaying = isPlaying,
            isLoading = isLoading,
            scrubTarget = scrubTarget,
            focusRequester = scrubberFocus,
            onScrub = onScrub,
            onSelect = onSelectOnScrubber,
            onDown = onOpenUpNext,
        )
        AnimatedVisibility(
            visible = upNextOpen,
            enter = expandVertically(tween(300)) + fadeIn(tween(240)),
            exit = shrinkVertically(tween(260)) + fadeOut(tween(180)),
        ) {
            Column {
                Spacer(modifier = Modifier.height(18.dp))
                upNext()
            }
        }
    }
}

@Composable
private fun TvTransportButton(
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 37.dp,
    badge: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .tvLift(interaction, CircleShape, focusedScale = 1.1f, elevation = 10.dp)
            .tvPlatter(interaction, resting = if (active) TvGlass.FillSelected else TvGlass.Fill)
            .tvClick(interaction, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
                modifier = Modifier.size(size * 0.46f),
            )
        } else if (badge != null) {
            Text(
                text = badge,
                style = TvType.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.W700),
                color = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
            )
        }
    }
}

@Composable
private fun TvScrubber(
    position: TvPlaybackPosition,
    durationMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    scrubTarget: Long?,
    focusRequester: FocusRequester,
    onScrub: (Long) -> Unit,
    onSelect: () -> Unit,
    onDown: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) while (true) withFrameNanos { frame.longValue = it }
    }
    val thickness by animateDpAsState(if (focused) 6.dp else 4.dp, tween(160), label = "scrubThickness")

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .focusRequester(focusRequester)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> { onScrub(-10_000L); true }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> { onScrub(10_000L); true }
                        KeyEvent.KEYCODE_DPAD_DOWN -> { onDown(); true }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onSelect(); true
                        }
                        else -> false
                    }
                }
                .focusable(interactionSource = interaction)
                .drawBehind {
                    val now = frame.longValue
                    val shown = scrubTarget ?: livePosition(position, isPlaying, now, durationMs)
                    val fraction = if (durationMs > 0) (shown.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                    val h = thickness.toPx()
                    val top = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (focused) 0.30f else 0.22f),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, h),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (focused) 1f else 0.88f),
                        topLeft = Offset(0f, top),
                        size = Size(size.width * fraction, h),
                        cornerRadius = radius,
                    )
                    if (focused) {
                        val x = (size.width * fraction).coerceIn(h, size.width - h)
                        drawCircle(Color.White, radius = h * 1.15f, center = Offset(x, size.height / 2f))
                    }
                },
        )
        TvScrubTimes(
            position = position,
            durationMs = durationMs,
            scrubTarget = scrubTarget,
            isLoading = isLoading,
        )
    }
}

private fun livePosition(position: TvPlaybackPosition, isPlaying: Boolean, frameNanos: Long, durationMs: Long): Long {
    val read = position.positionMs
    if (!isPlaying || !position.advancing || position.sampledAtNanos == 0L || frameNanos == 0L) return read
    val elapsed = ((frameNanos - position.sampledAtNanos) / 1_000_000L).coerceAtLeast(0L)
    return if (durationMs > 0L) (read + elapsed).coerceAtMost(durationMs) else read + elapsed
}

@Composable
private fun TvScrubTimes(
    position: TvPlaybackPosition,
    durationMs: Long,
    scrubTarget: Long?,
    isLoading: Boolean,
) {
    val shown = scrubTarget ?: position.positionMs
    val remaining = (durationMs - shown).coerceAtLeast(0L)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = formatDurationMs(shown), style = TvType.Caption, color = TvGlass.TextSecondary)
        Text(
            text = when {
                isLoading -> "Loading…"
                durationMs > 0L -> "-${formatDurationMs(remaining)}"
                else -> "—"
            },
            style = TvType.Caption,
            color = TvGlass.TextSecondary,
        )
    }
}

@Composable
private fun TvQualityLine(
    format: FormatEntity?,
    modifier: Modifier = Modifier,
) {
    val fmt = format ?: return
    val codec = fmt.codecLabel()
    val rate = fmt.sampleRate?.takeIf { it > 0 }?.let { hz ->
        val khz = hz / 1000f
        if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
    }
    val kbps = fmt.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }
    val detail = listOfNotNull(codec, rate, kbps).joinToString(" · ")
    if (detail.isBlank()) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = detail,
                style = TvType.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.W600),
                color = TvGlass.TextPrimary.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
internal fun TvUpNext(
    upcoming: List<Pair<Int, TvTrack>>,
    shuffle: Boolean,
    repeatMode: Int,
    autoplay: Boolean,
    firstCardFocus: FocusRequester,
    onJump: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Up Next",
                style = TvType.Headline,
                color = TvGlass.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvTransportButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    active = shuffle,
                    size = 32.dp,
                    onClick = onToggleShuffle,
                )
                TvTransportButton(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) null else Icons.Rounded.Repeat,
                    contentDescription = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Repeat One"
                        Player.REPEAT_MODE_ALL -> "Repeat All"
                        else -> "Repeat Off"
                    },
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    badge = if (repeatMode == Player.REPEAT_MODE_ONE) "1" else null,
                    size = 32.dp,
                    onClick = onCycleRepeat,
                )
                TvTransportButton(
                    icon = Icons.Rounded.AllInclusive,
                    contentDescription = "Autoplay",
                    active = autoplay,
                    size = 32.dp,
                    onClick = onToggleAutoplay,
                )
            }
        }
        if (upcoming.isEmpty()) {
            Text(
                text = if (autoplay) "Similar music will play when this track ends." else "Nothing is queued after this song.",
                style = TvType.Callout,
                color = TvGlass.TextSecondary,
                modifier = Modifier
                    .padding(vertical = 21.dp)
                    .focusRequester(firstCardFocus)
                    .focusable(),
            )
        } else {
            TvRow(
                items = upcoming,
                key = { "${it.first}:${it.second.id}" },
                leading = 0.dp,
                trailing = 19.dp,
                spacing = 16.dp,
                top = 13.dp,
                bottom = 5.dp,
            ) { i, (mediaIndex, track) ->
                TvLockup(
                    title = track.title,
                    subtitle = track.artist,
                    artworkUrl = track.artworkUrl,
                    width = 99.dp,
                    onClick = { onJump(mediaIndex) },
                    modifier = if (i == 0) Modifier.focusRequester(firstCardFocus) else Modifier,
                )
            }
        }
    }
}

internal enum class TvFlash { Play, Pause, Next, Previous }

@Composable
internal fun TvFlashGlyph(flash: TvFlash?, tick: Int, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        alpha.snapTo(1f)
        delay(420)
        alpha.animateTo(0f, tween(360))
    }
    val shown = flash ?: return
    Box(
        modifier = modifier
            .size(94.dp)
            .graphicsLayer {
                this.alpha = alpha.value
                val s = 0.92f + 0.08f * alpha.value
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.34f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = when (shown) {
                TvFlash.Play -> Icons.Rounded.PlayArrow
                TvFlash.Pause -> Icons.Rounded.Pause
                TvFlash.Next -> Icons.Rounded.SkipNext
                TvFlash.Previous -> Icons.Rounded.SkipPrevious
            },
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
internal fun TvNothingPlaying(onBrowse: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(38.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = TvGlass.TextTertiary,
            modifier = Modifier.size(58.dp),
        )
        Spacer(modifier = Modifier.height(19.dp))
        Text(text = "Not Playing", style = TvType.Title, color = TvGlass.TextPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Choose something from Home, Explore or your Library.",
            style = TvType.Callout,
            color = TvGlass.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 384.dp),
        )
        Spacer(modifier = Modifier.height(22.dp))
        TvButton(
            text = "Browse Home",
            isPrimary = true,
            onClick = onBrowse,
            modifier = Modifier.tvInitialFocus(),
        )
    }
}
