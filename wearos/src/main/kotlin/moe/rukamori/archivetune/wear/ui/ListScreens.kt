/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.ui

import android.app.RemoteInput
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import moe.rukamori.archivetune.wear.R
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.data.NowPlayingState
import moe.rukamori.archivetune.wear.data.StandaloneTrack
import moe.rukamori.archivetune.wear.data.WearMode
import kotlin.math.roundToInt

@Composable
fun QueueScreen(
    queue: List<WearProtocol.QueueItem>,
    onRequestRefresh: () -> Unit,
    onSelectIndex: (Int) -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberScalingLazyListState()

    LaunchedEffect(Unit) {
        onRequestRefresh()
    }

    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ListHeader {
                    Text(stringResource(R.string.up_next))
                }
            }

            if (queue.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.queue_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            } else {
                items(queue, key = { "${it.index}_${it.mediaId}" }) { item ->
                    val colors =
                        if (item.isCurrent) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        }
                    Button(
                        onClick = {
                            WearHaptics.click(context)
                            onSelectIndex(item.index)
                        },
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                text = item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        secondaryLabel = {
                            if (item.artist.isNotBlank()) {
                                Text(
                                    text = item.artist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        icon =
                            if (item.isCurrent) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}

@Composable
fun MoreScreen(
    state: NowPlayingState,
    mode: WearMode,
    outputs: List<WearProtocol.OutputRoute>,
    onSwitchMode: (WearMode) -> Unit,
    onOpenSearch: () -> Unit,
    onRequestOutputs: () -> Unit,
    onSelectOutput: (String) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onSetVolume: (Float) -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberScalingLazyListState()

    LaunchedEffect(mode) {
        if (mode == WearMode.PHONE_REMOTE) {
            onRequestOutputs()
        }
    }

    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ListHeader { Text(stringResource(R.string.mode_section_title)) }
            }

            // Primary: Phone Music Control
            item {
                Button(
                    onClick = {
                        WearHaptics.click(context)
                        onSwitchMode(WearMode.PHONE_REMOTE)
                    },
                    colors =
                        if (mode == WearMode.PHONE_REMOTE) {
                            ButtonDefaults.buttonColors()
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                    label = { Text(stringResource(R.string.mode_phone_title)) },
                    secondaryLabel = { Text(stringResource(R.string.mode_phone_sub)) },
                )
            }

            // Secondary: Standalone Watch Player
            item {
                Button(
                    onClick = {
                        WearHaptics.click(context)
                        onSwitchMode(WearMode.STANDALONE)
                    },
                    colors =
                        if (mode == WearMode.STANDALONE) {
                            ButtonDefaults.buttonColors()
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.Headphones, contentDescription = null) },
                    label = { Text(stringResource(R.string.mode_standalone_title)) },
                    secondaryLabel = { Text(stringResource(R.string.mode_standalone_sub)) },
                )
            }

            item {
                FilledTonalButton(
                    onClick = {
                        WearHaptics.click(context)
                        onOpenSearch()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text(stringResource(R.string.search_music)) },
                )
            }

            item {
                ListHeader { Text(stringResource(R.string.more)) }
            }

            item {
                SwitchButton(
                    checked = state.shuffleEnabled,
                    onCheckedChange = {
                        WearHaptics.tick(context)
                        onToggleShuffle()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.Shuffle, contentDescription = null) },
                    label = { Text(stringResource(R.string.shuffle)) },
                )
            }

            item {
                FilledTonalButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onCycleRepeat()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            imageVector =
                                if (state.repeatMode == WearProtocol.REPEAT_ONE) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                },
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(R.string.repeat)) },
                    secondaryLabel = {
                        Text(
                            when (state.repeatMode) {
                                WearProtocol.REPEAT_ALL -> stringResource(R.string.repeat_all)
                                WearProtocol.REPEAT_ONE -> stringResource(R.string.repeat_one)
                                else -> stringResource(R.string.repeat_off)
                            },
                        )
                    },
                )
            }

            item {
                FilledTonalButton(
                    onClick = {
                        WearHaptics.tick(context)
                        onToggleLike()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            imageVector =
                                if (state.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(stringResource(if (state.liked) R.string.loved else R.string.love))
                    },
                )
            }

            // Volume stepper
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            WearHaptics.tick(context)
                            onSetVolume((state.volume - 0.1f).coerceIn(0f, 1f))
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null)
                    }
                    Text(
                        text = "${stringResource(R.string.volume)} ${(state.volume * 100f).roundToInt()}%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    FilledTonalIconButton(
                        onClick = {
                            WearHaptics.tick(context)
                            onSetVolume((state.volume + 0.1f).coerceIn(0f, 1f))
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                    }
                }
            }

            if (mode == WearMode.PHONE_REMOTE) {
                item {
                    ListHeader { Text(stringResource(R.string.output)) }
                }

                if (outputs.isEmpty()) {
                    item {
                        FilledTonalButton(
                            onClick = { onSelectOutput("wear_watch") },
                            modifier = Modifier.fillMaxWidth(),
                            icon = { Icon(Icons.Rounded.Watch, contentDescription = null) },
                            label = { Text(stringResource(R.string.this_watch)) },
                            secondaryLabel = { Text(stringResource(R.string.watch_speaker)) },
                        )
                    }
                } else {
                    items(outputs, key = { it.id }) { route ->
                        Button(
                            onClick = {
                                WearHaptics.click(context)
                                onSelectOutput(route.id)
                            },
                            colors =
                                if (route.isActive) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                            modifier = Modifier.fillMaxWidth(),
                            icon = {
                                Icon(
                                    imageVector =
                                        when (route.type) {
                                            WearProtocol.OUTPUT_WATCH -> Icons.Rounded.Watch
                                            WearProtocol.OUTPUT_BLUETOOTH -> Icons.Rounded.Bluetooth
                                            WearProtocol.OUTPUT_WIRED -> Icons.Rounded.Headphones
                                            WearProtocol.OUTPUT_USB -> Icons.Rounded.Usb
                                            WearProtocol.OUTPUT_PHONE_SPEAKER -> Icons.Rounded.PhoneAndroid
                                            else -> Icons.Rounded.Speaker
                                        },
                                    contentDescription = null,
                                )
                            },
                            label = {
                                Text(
                                    text = route.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            secondaryLabel =
                                if (route.isActive) {
                                    {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    results: List<StandaloneTrack>,
    isSearching: Boolean,
    error: String?,
    onSearch: (String) -> Unit,
    onSelectTrack: (StandaloneTrack, List<StandaloneTrack>) -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberScalingLazyListState()
    val inputKey = "jusplayer_watch_query"
    val searchHint = stringResource(R.string.search_hint)

    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            val bundle = RemoteInput.getResultsFromIntent(res.data)
            val typed = bundle?.getCharSequence(inputKey)?.toString()?.trim()
            if (!typed.isNullOrBlank()) {
                onSearch(typed)
            }
        }

    fun openRemoteInput() {
        WearHaptics.tick(context)
        val remoteInput =
            RemoteInput.Builder(inputKey)
                .setLabel(searchHint)
                .build()
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
        runCatching { launcher.launch(intent) }
    }

    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ListHeader { Text(stringResource(R.string.mode_standalone_title)) }
            }

            item {
                Button(
                    onClick = ::openRemoteInput,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text(stringResource(R.string.search_music)) },
                )
            }

            if (isSearching) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.searching),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            } else if (!error.isNullOrBlank()) {
                item {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
            } else if (results.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
                val quickTags = listOf("Lo-fi Beats", "Trending Hits", "Workout", "Acoustic")
                items(quickTags) { tag ->
                    FilledTonalButton(
                        onClick = {
                            WearHaptics.tick(context)
                            onSearch(tag)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tag) },
                    )
                }
            } else {
                items(results, key = { it.id }) { track ->
                    FilledTonalButton(
                        onClick = {
                            WearHaptics.click(context)
                            onSelectTrack(track, results)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                text = track.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        secondaryLabel = {
                            Text(
                                text =
                                    buildString {
                                        append(track.artist)
                                        if (track.durationMs > 0L) {
                                            append(" • ")
                                            append(formatDurationMs(track.durationMs))
                                        }
                                    },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}
