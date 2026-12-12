// Ported from BitChord for Wear OS (https://github.com/kushagrasinghx/BitChord) — GPL-3.0.
// Their structure (player at the root, swipe to Up Next/More, ambient overlay)
// over JusPlayer's local player instead of a phone link: the watch is its own
// player here, the way JusPlayer TV is, so Browse/Search/Detail/Explore join
// the stolen player screens.
package moe.rukamori.archivetune.ui.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.provider.Settings
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.settings.AppSettings
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.data.model.artworkAt
import moe.rukamori.archivetune.playback.PlayerState
import moe.rukamori.archivetune.playback.WearPlayerBridge
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.utils.WifiNetworkRequester
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.wear.NOW_PLAYING_PATH
import moe.rukamori.archivetune.wear.WATCH_PLAYER_CONFIG_PATH
import moe.rukamori.archivetune.wear.WatchAlwaysOn
import moe.rukamori.archivetune.ui.wear.data.NowPlaying
import moe.rukamori.archivetune.ui.wear.data.Queue
import moe.rukamori.archivetune.ui.wear.data.QueueRow
import moe.rukamori.archivetune.ui.wear.data.Volume
import moe.rukamori.archivetune.ui.wear.player.AmbientPlayer
import moe.rukamori.archivetune.ui.wear.player.LocalAmbient
import moe.rukamori.archivetune.ui.wear.player.MoreScreen
import moe.rukamori.archivetune.ui.wear.player.NowPlayingScreen
import moe.rukamori.archivetune.ui.wear.player.PlayerActions
import moe.rukamori.archivetune.ui.wear.player.QueueScreen
import moe.rukamori.archivetune.ui.wear.screens.WearBrowseScreen
import moe.rukamori.archivetune.ui.wear.screens.WearLyricsScreen
import moe.rukamori.archivetune.ui.wear.screens.WearPhoneScreen
import moe.rukamori.archivetune.playback.toMediaItem
import moe.rukamori.archivetune.ui.wear.screens.WearSleepTimerScreen
import moe.rukamori.archivetune.ui.wear.screens.WearSongActionsScreen
import moe.rukamori.archivetune.ui.wear.screens.WearDetailScreen
import moe.rukamori.archivetune.ui.wear.screens.WearExploreScreen
import moe.rukamori.archivetune.ui.wear.screens.WearSearchScreen
import moe.rukamori.archivetune.ui.wear.screens.WearSettingsScreen
import moe.rukamori.archivetune.ui.wear.screens.WearSignInScreen
import moe.rukamori.archivetune.ui.wear.theme.MeshBackground
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush
import moe.rukamori.archivetune.ui.wear.theme.Secondary
import moe.rukamori.archivetune.ui.wear.theme.WearType

private const val PLAYER = "player"
private const val QUEUE = "queue"
private const val MORE = "more"
private const val BROWSE = "browse"
private const val SEARCH = "search"
private const val DETAIL = "detail"
private const val EXPLORE = "explore"
private const val SETTINGS = "settings"
private const val PHONE = "phone"
private const val LYRICS = "lyrics"
private const val TIMER = "timer"
private const val ACTIONS = "song-actions"
private const val SIGNIN = "sign-in"

/** Player at the root; the rest swipe away back to it, as every watch app does. */
@Composable
fun WearApp(
    viewModel: MainViewModel,
    bridge: WearPlayerBridge?,
    playerState: PlayerState,
) {
    val nav = rememberSwipeDismissableNavController()
    val ambient = LocalAmbient.current
    val context = LocalContext.current

    val library by viewModel.library.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val likedIds = remember(library) {
        (library as? UiState.Success)?.data?.likedSongs?.mapTo(hashSetOf()) { it.videoId } ?: emptySet()
    }

    // The phone sends the cover and its mesh colours; the watch computes both
    // itself — a 240px decode for the disc, a Palette for the backdrop.
    var artwork by remember { mutableStateOf<ImageBitmap?>(null) }
    var meshColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    val artworkUrl = playerState.song?.thumbnailUrl
    LaunchedEffect(artworkUrl) {
        artwork = null
        meshColors = emptyList()
        if (artworkUrl.isNullOrBlank()) return@LaunchedEffect
        val loader = ImageLoader(context)
        val bitmap: android.graphics.Bitmap? = runCatching {
            val request = ImageRequest.Builder(context)
                .data(artworkUrl.artworkAt(480))
                .size(480, 480)
                .allowHardware(false)
                .build()
            loader.execute(request).image?.toBitmap()
        }.getOrNull()
        if (bitmap != null) {
            artwork = bitmap.asImageBitmap()
            meshColors = runCatching {
                val palette = Palette.from(bitmap).generate()
                listOfNotNull(
                    palette.getDominantColor(0),
                    palette.getVibrantColor(0),
                    palette.getMutedColor(0),
                    palette.getDarkVibrantColor(0),
                ).filter { it != 0 }.map { Color(it) }
            }.getOrDefault(emptyList())
        }
    }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    var volume by remember {
        mutableStateOf(
            Volume(
                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
                audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            ),
        )
    }
    fun adjustVolume(steps: Int) {
        when {
            steps > 0 -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            steps < 0 -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
            else -> return
        }
        volume = Volume(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
        )
    }

    fun openWifiSettings() {
        // Wear's own add-network screen; generic Wi-Fi settings as fallback (docs pattern).
        val intent = Intent("com.google.android.clockwork.settings.connectivity.wifi.ADD_NETWORK_SETTINGS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
            }
        }
    }

    val watchPlayerConfig by AppSettings.watchPlayerConfig.collectAsStateWithLifecycle()

    // Phone-pushed player config: pull on open, and listen in-process while
    // running (the background listener service never fires on OxygenOS —
    // GMS can't start it; an in-process DataClient listener needs no start).
    val applyConfigBytes: (ByteArray) -> Unit = { bytes ->
        AppSettings.applyWatchPlayerConfig(context, String(bytes, Charsets.UTF_8))
    }
    LaunchedEffect(Unit) {
        val uri = Uri.parse("wear://*$WATCH_PLAYER_CONFIG_PATH")
        val buffer = withContext(Dispatchers.IO) {
            runCatching {
                Tasks.await(
                    Wearable.getDataClient(context).getDataItems(uri),
                    10,
                    java.util.concurrent.TimeUnit.SECONDS,
                )
            }.getOrNull()
        }
        buffer?.let { items ->
            for (item in items) {
                val bytes = item.data ?: continue
                applyConfigBytes(bytes)
            }
            items.release()
        }
    }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        val listener = com.google.android.gms.wearable.DataClient.OnDataChangedListener { events ->
            for (event in events) {
                if (event.dataItem.uri.path != WATCH_PLAYER_CONFIG_PATH) continue
                val bytes = event.dataItem.data ?: continue
                Log.d("WatchPlayerCfg", "in-process data changed: ${event.dataItem.uri.path}")
                applyConfigBytes(bytes)
            }
        }
        client.addListener(listener)
        onDispose { client.removeListener(listener) }
    }

    var wifiState by remember { mutableStateOf<WifiNetworkRequester.WifiState>(WifiNetworkRequester.WifiState.Idle) }
    LaunchedEffect(bridge) {
        bridge?.connection?.service?.wearWifiState?.collect { wifiState = it }
    }
    val latestWifiState by androidx.compose.runtime.rememberUpdatedState(wifiState)

    var shuffleOn by remember { mutableStateOf(false) }
    LaunchedEffect(playerState.song?.videoId, bridge) {
        shuffleOn = bridge?.player?.shuffleModeEnabled ?: false
    }

    val song = playerState.song
    val np = song?.let {
        NowPlaying(
            mediaId = it.videoId,
            title = it.title,
            artist = it.artist,
            album = it.albumName.orEmpty(),
            playing = playerState.isPlaying,
            advancing = playerState.isPlaying && !playerState.isLoading,
            positionMs = playerState.position.positionMs,
            positionAt = System.currentTimeMillis(),
            durationMs = playerState.durationMs,
            speed = 1f,
            hasPrevious = playerState.queueIndex > 0,
            hasNext = playerState.queueIndex < playerState.queue.lastIndex,
            liked = it.videoId in likedIds,
            canLike = signedIn && it.localUri == null && !it.videoId.startsWith("file:"),
            shuffle = shuffleOn,
            repeatMode = playerState.repeatMode,
            colors = meshColors,
            artId = it.thumbnailUrl,
        )
    }
    // Mirror now-playing to the phone so its appearance preview shows the real song.
    LaunchedEffect(song?.videoId, playerState.isPlaying) {
        val current = song
        val payload = if (current == null) {
            org.json.JSONObject().put("title", "").toString()
        } else {
            org.json.JSONObject()
                .put("title", current.title)
                .put("artist", current.artist)
                .put("artwork", current.thumbnailUrl.orEmpty())
                .put("playing", playerState.isPlaying)
                .put("position", playerState.position.positionMs)
                .put("duration", playerState.durationMs)
                .toString()
        }
        val request = com.google.android.gms.wearable.PutDataRequest.create(NOW_PLAYING_PATH).apply {
            data = payload.toByteArray(Charsets.UTF_8)
        }.setUrgent()
        Wearable.getDataClient(context).putDataItem(request)
    }

    val queue = Queue(
        rows = playerState.queue.mapIndexed { index, s -> QueueRow(index, s.title, s.artist, null) },
        currentIndex = playerState.queueIndex,
        mediaId = song?.videoId.orEmpty(),
    )

    val openDetail: (String, String, String, String?, BrowseType) -> Unit = { browseId, title, subtitle, thumb, type ->
        if (browseId.isNotBlank()) {
            viewModel.openDetail(browseId, title, subtitle, thumb, type)
            nav.navigate(DETAIL)
        }
    }
    // Destination lambdas capture values from their first composition, so
    // anything that changes after the bridge lands goes through these.
    val latestBridge by androidx.compose.runtime.rememberUpdatedState(bridge)
    val playSongs: (List<Song>, Int) -> Unit = { songs, index ->
        latestBridge?.playSongs(songs, index)
        nav.popBackStack(PLAYER, inclusive = false)
    }
    val playShuffled: (List<Song>) -> Unit = { songs ->
        val b = latestBridge
        if (b != null && !b.player.shuffleModeEnabled) b.toggleShuffle()
        shuffleOn = b?.player?.shuffleModeEnabled ?: shuffleOn
        b?.playSongs(songs, 0)
        nav.popBackStack(PLAYER, inclusive = false)
    }
    val currentSong by androidx.compose.runtime.rememberUpdatedState(song)
    val actions = remember(bridge, viewModel) {
        PlayerActions(
            togglePlay = {
                val b = bridge
                if (b != null) {
                    if (b.isPlaying) b.pause() else b.play()
                }
            },
            next = { bridge?.seekToNextMediaItem() },
            previous = { bridge?.seekToPrevious() },
            toggleLike = { currentSong?.videoId?.let(viewModel::toggleLike) },
            volume = ::adjustVolume,
            seekTo = { bridge?.seekTo(it) },
            openQueue = { nav.navigate(QUEUE) },
            openMore = { nav.navigate(MORE) },
            openLyrics = { nav.navigate(LYRICS) },
        )
    }

    val latestNp by androidx.compose.runtime.rememberUpdatedState(np)
    val latestQueue by androidx.compose.runtime.rememberUpdatedState(queue)
    val latestArtwork by androidx.compose.runtime.rememberUpdatedState(artwork)
    val latestVolume by androidx.compose.runtime.rememberUpdatedState(volume)
    val latestActions by androidx.compose.runtime.rememberUpdatedState(actions)
    val latestPlaySongs by androidx.compose.runtime.rememberUpdatedState(playSongs)
    val latestPlayShuffled by androidx.compose.runtime.rememberUpdatedState(playShuffled)
    val latestSongId by androidx.compose.runtime.rememberUpdatedState(song?.videoId)
    var actionSong by remember { mutableStateOf<Song?>(null) }
    val openActions: (Song) -> Unit = { tapped ->
        actionSong = tapped
        nav.navigate(ACTIONS)
    }
    val latestPosition by androidx.compose.runtime.rememberUpdatedState(playerState.position.positionMs)
    val latestDuration by androidx.compose.runtime.rememberUpdatedState(playerState.durationMs)

    val showAmbient = ambient.active && np != null && watchPlayerConfig.alwaysOn != WatchAlwaysOn.OFF
    // No pill behind the clock: the mesh runs right up to the bezel.
    AppScaffold(timeText = { TimeText(backgroundColor = Color.Transparent) }) {
        // Kept composed under the ambient player so waking up lands exactly
        // where it was. Alpha 0 is skipped at draw time, so it costs nothing
        // while the always-on screen is up.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (showAmbient) 0f else 1f }) {
            SwipeDismissableNavHost(navController = nav, startDestination = PLAYER) {
                composable(PLAYER) {
                    val currentNp = latestNp
                    Box(Modifier.fillMaxSize()) {
                        when {
                            latestBridge == null -> Connecting()
                            currentNp != null -> NowPlayingScreen(
                                np = currentNp,
                                artwork = latestArtwork,
                                volume = latestVolume,
                                actions = latestActions,
                                config = watchPlayerConfig,
                            )
                            else -> NothingPlaying(
                                onBrowse = { nav.navigate(BROWSE) },
                                onSearch = { nav.navigate(SEARCH) },
                            )
                        }
                        if (currentNp == null && latestWifiState == WifiNetworkRequester.WifiState.Unavailable) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 18.dp),
                            ) {
                                Text(
                                    text = "Wi-Fi unavailable",
                                    style = WearType.caption,
                                    color = Secondary,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(6.dp))
                                Pill(text = "Wi-Fi settings", onClick = ::openWifiSettings)
                            }
                        }
                    }
                }
                composable(QUEUE) {
                    QueueScreen(
                        queue = latestQueue,
                        playingId = latestSongId,
                        onRequest = {},
                        onPlay = { index ->
                            latestBridge?.seekToDefaultPosition(index)
                            nav.popBackStack()
                        },
                        onRemove = { index -> latestBridge?.removeMediaItems(index, index + 1) },
                    )
                }
                composable(MORE) {
                    MoreScreen(
                        np = latestNp,
                        onToggleShuffle = {
                            latestBridge?.toggleShuffle()
                            shuffleOn = latestBridge?.player?.shuffleModeEnabled ?: shuffleOn
                        },
                        onCycleRepeat = { latestBridge?.toggleRepeatMode() },
                        onToggleLike = latestActions.toggleLike,
                        onOpenBrowse = { nav.navigate(BROWSE) },
                        onOpenSearch = { nav.navigate(SEARCH) },
                        onOpenPhone = { nav.navigate(PHONE) },
                        onOpenExplore = { nav.navigate(EXPLORE) },
                        onOpenSettings = { nav.navigate(SETTINGS) },
                        wifiUnavailable = latestWifiState == WifiNetworkRequester.WifiState.Unavailable,
                        onOpenWifiSettings = ::openWifiSettings,
                        onOpenLyrics = { nav.navigate(LYRICS) },
                        onOpenSleepTimer = { nav.navigate(TIMER) },
                    )
                }
                composable(BROWSE) {
                    WearBrowseScreen(
                        viewModel = viewModel,
                        onPlaySong = latestPlaySongs,
                        onOpenDetail = openDetail,
                        onOpenSearch = { nav.navigate(SEARCH) },
                        onSongMenu = openActions,
                    )
                }
                composable(SEARCH) {
                    WearSearchScreen(
                        viewModel = viewModel,
                        onPlaySong = latestPlaySongs,
                        onOpenDetail = openDetail,
                        onSongMenu = openActions,
                    )
                }
                composable(DETAIL) {
                    val stack by viewModel.detailStack.collectAsStateWithLifecycle()
                    val page = stack.lastOrNull()
                    if (page == null) {
                        MessageBox { Text(stringResource(R.string.loading), style = WearType.subtitle, color = Secondary) }
                    } else {
                        WearDetailScreen(
                            page = page,
                            onPlaySong = latestPlaySongs,
                            onPlayShuffled = latestPlayShuffled,
                            onToggleSubscription = viewModel::toggleSubscription,
                            onOpenDetail = openDetail,
                            onSongMenu = openActions,
                        )
                    }
                }
                composable(EXPLORE) {
                    WearExploreScreen(
                        viewModel = viewModel,
                        onPlaySong = latestPlaySongs,
                        onOpenDetail = openDetail,
                        onSongMenu = openActions,
                    )
                }
                composable(SETTINGS) {
                    WearSettingsScreen(
                        viewModel = viewModel,
                        onOpenSignIn = { nav.navigate(SIGNIN) },
                    )
                }
                composable(SIGNIN) {
                    WearSignInScreen(viewModel = viewModel) { nav.popBackStack(SETTINGS, inclusive = false) }
                }
                composable(PHONE) {
                    WearPhoneScreen()
                }
                composable(LYRICS) {
                    WearLyricsScreen(
                        viewModel = viewModel,
                        song = currentSong,
                        positionMs = latestPosition,
                        durationMs = latestDuration,
                    )
                }
                composable(TIMER) {
                    WearSleepTimerScreen()
                }
                composable(ACTIONS) {
                    val target = actionSong
                    if (target == null) {
                        MessageBox { Text("No song selected", style = WearType.subtitle, color = Secondary) }
                    } else {
                        WearSongActionsScreen(
                            song = target,
                            liked = target.videoId in likedIds,
                            canLike = signedIn && target.localUri == null && !target.videoId.startsWith("file:"),
                            onPlayNext = {
                                latestBridge?.addMediaItem(0, target.toMediaItem())
                                nav.popBackStack()
                            },
                            onAddToQueue = {
                                latestBridge?.addMediaItem(target.toMediaItem())
                                nav.popBackStack()
                            },
                            onToggleLike = {
                                viewModel.toggleLike(target.videoId)
                                nav.popBackStack()
                            },
                            onOpenArtist = { openDetail(target.artistId.orEmpty(), target.artist, "", null, BrowseType.ARTIST) },
                            onOpenAlbum = { openDetail(target.albumId.orEmpty(), target.albumName.orEmpty(), "", null, BrowseType.ALBUM) },
                        )
                    }
                }
            }
        }
        np?.takeIf { showAmbient }?.let { AmbientPlayer(it, ambient, watchPlayerConfig.alwaysOn) }
    }
}

@Composable
private fun Connecting() {
    Box(Modifier.fillMaxSize().background(WearCanvasBrush), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.connecting), style = WearType.subtitle, color = Secondary)
        }
    }
}

@Composable
private fun NothingPlaying(onBrowse: () -> Unit, onSearch: () -> Unit) {
    MessageBox {
        Text(stringResource(R.string.nothing_playing), style = WearType.title, color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.nothing_playing_body),
            style = WearType.rowSub,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Pill(text = stringResource(R.string.resume), onClick = onBrowse)
        Spacer(Modifier.height(8.dp))
        Pill(text = "Search", onClick = onSearch)
    }
}

@Composable
private fun MessageBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(WearCanvasBrush), contentAlignment = Alignment.Center) {
        MeshBackground(emptyList())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp),
            content = { content() },
        )
    }
}

/** The phone app's primary button: white, black label, fully rounded. */
@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .graphicsLayer {
                scaleX = if (pressed) 0.95f else 1f
                scaleY = if (pressed) 0.95f else 1f
            }
            .clip(CircleShape)
            .background(Color.White)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 9.dp),
    ) {
        Text(text, style = WearType.button, color = Color.Black)
    }
}
