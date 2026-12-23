/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import moe.rukamori.archivetune.wear.R
import moe.rukamori.archivetune.wear.data.ConnectionState
import moe.rukamori.archivetune.wear.data.WearMode
import moe.rukamori.archivetune.wear.data.WearModeController

@Composable
fun WearApp(isAmbient: Boolean) {
    val mode by WearModeController.mode.collectAsStateWithLifecycle()
    val connection by WearModeController.phoneConnection.collectAsStateWithLifecycle()
    val nowPlaying by WearModeController.activeNowPlaying.collectAsStateWithLifecycle()
    val queue by WearModeController.activeQueue.collectAsStateWithLifecycle()
    val outputs by WearModeController.phoneOutputs.collectAsStateWithLifecycle()
    val searchResults by WearModeController.searchResults.collectAsStateWithLifecycle()
    val isSearching by WearModeController.isSearching.collectAsStateWithLifecycle()
    val searchError by WearModeController.searchError.collectAsStateWithLifecycle()

    JusPlayerWearTheme {
        if (isAmbient && nowPlaying.hasTrack) {
            AmbientOverlay(state = nowPlaying, mode = mode)
            return@JusPlayerWearTheme
        }

        val navController = rememberSwipeDismissableNavController()
        AppScaffold {
            SwipeDismissableNavHost(
                navController = navController,
                startDestination = "player",
            ) {
                composable("player") {
                    when {
                        mode == WearMode.PHONE_REMOTE && connection == ConnectionState.Connecting -> {
                            ConnectingView(
                                onSwitchStandalone = {
                                    WearModeController.switchMode(WearMode.STANDALONE)
                                    navController.navigate("search")
                                },
                            )
                        }

                        mode == WearMode.PHONE_REMOTE &&
                            connection == ConnectionState.NoPhone &&
                            !nowPlaying.hasTrack -> {
                            NoPhoneView(
                                onRetry = WearModeController::reconnectPhone,
                                onUseStandalone = {
                                    WearModeController.switchMode(WearMode.STANDALONE)
                                    navController.navigate("search")
                                },
                            )
                        }

                        !nowPlaying.hasTrack -> {
                            EmptyPlayerView(
                                mode = mode,
                                onResumePhone = WearModeController::togglePlayPause,
                                onOpenSearch = {
                                    WearModeController.switchMode(WearMode.STANDALONE)
                                    navController.navigate("search")
                                },
                                onSwitchToPhone = {
                                    WearModeController.switchMode(WearMode.PHONE_REMOTE)
                                },
                            )
                        }

                        else -> {
                            NowPlayingScreen(
                                state = nowPlaying,
                                mode = mode,
                                onTogglePlayPause = WearModeController::togglePlayPause,
                                onNext = WearModeController::next,
                                onPrev = WearModeController::previous,
                                onToggleLike = WearModeController::toggleLike,
                                onVolumeChange = WearModeController::setVolume,
                                onOpenQueue = { navController.navigate("queue") },
                                onOpenSearch = { navController.navigate("search") },
                                onOpenMore = { navController.navigate("more") },
                            )
                        }
                    }
                }

                composable("queue") {
                    QueueScreen(
                        queue = queue,
                        onRequestRefresh = WearModeController::requestQueueRefresh,
                        onSelectIndex = { idx ->
                            WearModeController.playQueueIndex(idx)
                            navController.popBackStack()
                        },
                    )
                }

                composable("more") {
                    MoreScreen(
                        state = nowPlaying,
                        mode = mode,
                        outputs = outputs,
                        onSwitchMode = WearModeController::switchMode,
                        onOpenSearch = { navController.navigate("search") },
                        onRequestOutputs = WearModeController::requestOutputsRefresh,
                        onSelectOutput = WearModeController::selectOutput,
                        onToggleShuffle = WearModeController::toggleShuffle,
                        onCycleRepeat = WearModeController::cycleRepeat,
                        onToggleLike = WearModeController::toggleLike,
                        onSetVolume = WearModeController::setVolume,
                    )
                }

                composable("search") {
                    SearchScreen(
                        results = searchResults,
                        isSearching = isSearching,
                        error = searchError,
                        onSearch = WearModeController::searchStandalone,
                        onSelectTrack = { track, list ->
                            WearModeController.playStandaloneTrack(track, list)
                            navController.popBackStack("player", inclusive = false)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectingView(onSwitchStandalone: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(18.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            Text(
                text = stringResource(R.string.connecting),
                style = MaterialTheme.typography.titleMedium,
            )
            FilledTonalButton(
                onClick = onSwitchStandalone,
                icon = { Icon(Icons.Rounded.Headphones, contentDescription = null) },
                label = { Text(stringResource(R.string.use_standalone)) },
            )
        }
    }
}

@Composable
private fun NoPhoneView(
    onRetry: () -> Unit,
    onUseStandalone: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 18.dp),
    ) {
        Text(
            text = stringResource(R.string.no_phone_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.no_phone_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onUseStandalone,
            modifier = Modifier.fillMaxWidth(),
            icon = { Icon(Icons.Rounded.Headphones, contentDescription = null) },
            label = { Text(stringResource(R.string.use_standalone)) },
        )
        Spacer(modifier = Modifier.height(6.dp))
        FilledTonalButton(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
            icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
            label = { Text(stringResource(R.string.retry)) },
        )
    }
}

@Composable
private fun EmptyPlayerView(
    mode: WearMode,
    onResumePhone: () -> Unit,
    onOpenSearch: () -> Unit,
    onSwitchToPhone: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 18.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = JusPlayerGold,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.nothing_playing),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.nothing_playing_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (mode == WearMode.PHONE_REMOTE) {
            Button(
                onClick = onResumePhone,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                label = { Text(stringResource(R.string.resume)) },
            )
            Spacer(modifier = Modifier.height(6.dp))
            FilledTonalButton(
                onClick = onOpenSearch,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text(stringResource(R.string.use_standalone)) },
            )
        } else {
            Button(
                onClick = onOpenSearch,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text(stringResource(R.string.search_music)) },
            )
            Spacer(modifier = Modifier.height(6.dp))
            FilledTonalButton(
                onClick = onSwitchToPhone,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                label = { Text(stringResource(R.string.use_phone_remote)) },
            )
        }
    }
}
