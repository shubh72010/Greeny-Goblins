/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.wear.R
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.data.NowPlayingState
import moe.rukamori.archivetune.wear.data.WearMode
import kotlin.math.roundToInt

@Composable
fun NowPlayingScreen(
    state: NowPlayingState,
    mode: WearMode,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onToggleLike: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMore: () -> Unit,
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var nowElapsedMs by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    var showVolumeHud by remember { mutableStateOf(false) }

    LaunchedEffect(state.isPlaying, state.positionMs, state.receivedAtElapsedMs) {
        nowElapsedMs = android.os.SystemClock.elapsedRealtime()
        while (state.isPlaying) {
            delay(300L)
            nowElapsedMs = android.os.SystemClock.elapsedRealtime()
        }
    }

    LaunchedEffect(showVolumeHud, state.volume) {
        if (showVolumeHud) {
            delay(1600L)
            showVolumeHud = false
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val progress = state.progressFraction(nowElapsedMs)
    val elapsedMs = state.estimatedPositionMs(nowElapsedMs)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    val delta = -event.verticalScrollPixels / 450f
                    val nextVol = (state.volume + delta).coerceIn(0f, 1f)
                    onVolumeChange(nextVol)
                    showVolumeHud = true
                    WearHaptics.tick(context)
                    true
                },
    ) {
        MeshBackground(artwork = state.artwork, artworkKey = state.artworkKey)

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Mode + Output pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable {
                            WearHaptics.tick(context)
                            onOpenMore()
                        }
                        .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Icon(
                    imageVector =
                        when {
                            mode == WearMode.STANDALONE -> Icons.Rounded.Headphones
                            state.watchOutputActive -> Icons.Rounded.Watch
                            state.outputType == WearProtocol.OUTPUT_BLUETOOTH -> Icons.Rounded.Headphones
                            state.outputType == WearProtocol.OUTPUT_PHONE_SPEAKER -> Icons.Rounded.PhoneAndroid
                            else -> Icons.Rounded.Speaker
                        },
                    contentDescription = null,
                    tint = JusPlayerGold,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text =
                        if (mode == WearMode.STANDALONE) {
                            stringResource(R.string.mode_standalone_badge)
                        } else if (state.watchOutputActive) {
                            stringResource(R.string.this_watch)
                        } else {
                            state.outputName.ifBlank { stringResource(R.string.mode_phone_badge) }
                        },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Artwork + Title + Artist
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            ) {
                val artBitmap = state.artwork
                if (artBitmap != null) {
                    Image(
                        bitmap = artBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = state.title.ifBlank { stringResource(R.string.playing_now) },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().basicMarquee(),
                )
                Text(
                    text =
                        state.artist.ifBlank {
                            formatDurationMs(elapsedMs) +
                                if (state.durationMs > 0L) " / ${formatDurationMs(state.durationMs)}" else ""
                        },
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (state.durationMs > 0L) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.76f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.2f)),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(progress)
                                    .height(3.dp)
                                    .background(JusPlayerGold),
                        )
                    }
                }
            }

            // Primary transport row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onPrev()
                    },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.previous),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(JusPlayerGold)
                            .clickable {
                                WearHaptics.click(context)
                                onTogglePlayPause()
                            },
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                        )
                    } else {
                        Icon(
                            imageVector =
                                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription =
                                stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                IconButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onNext()
                    },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.next),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            // Bottom quick action row: Queue | Like | Search (Standalone) | More
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onOpenQueue()
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.up_next),
                        modifier = Modifier.size(18.dp),
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onToggleLike()
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector =
                            if (state.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription =
                            stringResource(if (state.liked) R.string.loved else R.string.love),
                        tint = if (state.liked) MaterialTheme.colorScheme.tertiary else Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onOpenSearch()
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search_music),
                        modifier = Modifier.size(18.dp),
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onOpenMore()
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.more),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (showVolumeHud) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.86f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${stringResource(R.string.volume)} ${(state.volume * 100f).roundToInt()}%",
                    fontSize = 11.sp,
                    color = JusPlayerGold,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
