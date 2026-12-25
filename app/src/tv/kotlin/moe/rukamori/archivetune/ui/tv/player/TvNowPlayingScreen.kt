package moe.rukamori.archivetune.ui.tv.player

import android.app.Activity
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalDatabase
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.constants.AutoLoadMoreKey
import moe.rukamori.archivetune.constants.JusPlayerCanvasKey
import moe.rukamori.archivetune.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import moe.rukamori.archivetune.di.LyricsHelperEntryPoint
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.extensions.toggleRepeatMode
import moe.rukamori.archivetune.lyrics.LyricsEntry
import moe.rukamori.archivetune.lyrics.LyricsUtils
import moe.rukamori.archivetune.ui.tv.components.TvAmbientBackdrop
import moe.rukamori.archivetune.ui.tv.components.TvDialog
import moe.rukamori.archivetune.ui.tv.components.TvListRow
import moe.rukamori.archivetune.ui.tv.components.tvInitialFocus
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.dialogs.TvQueueDialog
import moe.rukamori.archivetune.ui.tv.dialogs.TvSleepTimerDialog
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
fun TvNowPlayingScreen(
    onBack: () -> Unit,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()

    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val currentSong by (playerConnection?.currentSong ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState(initial = null)
    val dbLyrics by (playerConnection?.currentLyrics ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState(initial = null)
    val currentFormat by (playerConnection?.currentFormat ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState(initial = null)
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val playbackState by (playerConnection?.playbackState ?: remember { kotlinx.coroutines.flow.MutableStateFlow(Player.STATE_IDLE) })
        .collectAsState()
    val shuffle by (playerConnection?.shuffleModeEnabled ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val repeatMode by (playerConnection?.repeatMode ?: remember { kotlinx.coroutines.flow.MutableStateFlow(Player.REPEAT_MODE_OFF) })
        .collectAsState()
    val queueWindows by (playerConnection?.queueWindows ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) })
        .collectAsState()
    val currentWindowIndex by (playerConnection?.currentWindowIndex ?: remember { kotlinx.coroutines.flow.MutableStateFlow(-1) })
        .collectAsState()

    var autoplay by rememberPreference(AutoLoadMoreKey, true)
    val canvasEnabled by rememberPreference(JusPlayerCanvasKey, true)

    val lyricsHelper = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            LyricsHelperEntryPoint::class.java,
        ).lyricsHelper()
    }

    var fetchedLyrics by remember(currentMedia?.id) { mutableStateOf<String?>(null) }
    var lyricsLoading by remember(currentMedia?.id) { mutableStateOf(false) }

    LaunchedEffect(currentMedia?.id, dbLyrics?.lyrics) {
        val meta = currentMedia ?: return@LaunchedEffect
        val existing = dbLyrics?.lyrics
        if (!existing.isNullOrBlank()) {
            fetchedLyrics = existing
            lyricsLoading = false
            return@LaunchedEffect
        }
        lyricsLoading = true
        val fetched = runCatching { lyricsHelper.getLyrics(meta) }.getOrNull()
        fetchedLyrics = fetched
        lyricsLoading = false
    }

    val parsedLyrics = remember(fetchedLyrics) {
        val raw = fetchedLyrics
        if (raw.isNullOrBlank() || raw == LYRICS_NOT_FOUND) emptyList()
        else LyricsUtils.parseLyrics(raw)
    }

    val track = remember(currentMedia, currentSong) {
        currentMedia?.toTvTrack() ?: currentSong?.toTvTrack()
    }

    var positionState by remember { mutableStateOf(TvPlaybackPosition()) }
    LaunchedEffect(playerConnection, isPlaying, playbackState) {
        val player = playerConnection?.player ?: return@LaunchedEffect
        while (true) {
            positionState = TvPlaybackPosition(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { it > 0L } ?: ((track?.durationSec ?: 0) * 1000L),
                advancing = isPlaying && playbackState == Player.STATE_READY,
                sampledAtNanos = System.nanoTime(),
            )
            delay(if (isPlaying) 250L else 600L)
        }
    }

    val activity = context as? Activity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    if (track == null) {
        Box(modifier = modifier.fillMaxSize().background(TvGlass.Canvas)) {
            TvNothingPlaying(onBrowse = onBack)
        }
        return
    }

    var lyricsOn by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var upNextOpen by remember { mutableStateOf(false) }
    var showQueueDialog by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showMoreDialog by remember { mutableStateOf(false) }
    var showSongActions by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var scrubTarget by remember { mutableStateOf<Long?>(null) }
    var scrubCommitTick by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf<TvFlash?>(null) }
    var flashTick by remember { mutableIntStateOf(0) }

    val scrubberFocus = remember { FocusRequester() }
    val firstUpNextFocus = remember { FocusRequester() }
    val stageFocus = remember { FocusRequester() }

    LaunchedEffect(controlsVisible, isPlaying, interactionTick, upNextOpen, showMoreDialog) {
        if (controlsVisible && isPlaying && !upNextOpen && !showMoreDialog && !showQueueDialog && !showSleepTimer) {
            delay(6500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(scrubCommitTick) {
        val target = scrubTarget ?: return@LaunchedEffect
        delay(420L)
        playerConnection?.player?.seekTo(target)
        scrubTarget = null
    }

    BackHandler {
        when {
            showMoreDialog -> showMoreDialog = false
            showQueueDialog -> showQueueDialog = false
            showSleepTimer -> showSleepTimer = false
            upNextOpen -> upNextOpen = false
            !controlsVisible -> controlsVisible = true
            else -> onBack()
        }
    }

    val upcoming = remember(queueWindows, currentWindowIndex) {
        if (currentWindowIndex < 0) emptyList()
        else queueWindows.drop(currentWindowIndex + 1).mapNotNull { w ->
            val meta = w.mediaItem.metadata ?: return@mapNotNull null
            w.firstPeriodIndex to meta.toTvTrack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TvGlass.Canvas)
            .focusRequester(stageFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interactionTick++
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        val wasPlaying = isPlaying
                        playerConnection?.player?.togglePlayPause()
                        flash = if (wasPlaying) TvFlash.Pause else TvFlash.Play
                        flashTick++
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        playerConnection?.seekToNext()
                        flash = TvFlash.Next
                        flashTick++
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        playerConnection?.seekToPrevious()
                        flash = TvFlash.Previous
                        flashTick++
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            },
    ) {
        TvAmbientBackdrop(artworkUrl = track.artworkUrl)

        TvPlayerStage(
            track = track,
            position = positionState,
            lyrics = parsedLyrics,
            lyricsLoading = lyricsLoading,
            showLyrics = lyricsOn,
            controlsVisible = controlsVisible,
            isPlaying = isPlaying,
            canvasEnabled = canvasEnabled,
            onSeek = { ms ->
                playerConnection?.player?.seekTo(ms)
                interactionTick++
            },
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(360)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            LaunchedEffect(Unit) {
                runCatching { scrubberFocus.requestFocus() }
            }
            TvTransport(
                track = track,
                format = currentFormat,
                isPlaying = isPlaying,
                isLoading = playbackState == Player.STATE_BUFFERING,
                position = positionState,
                durationMs = positionState.durationMs,
                scrubTarget = scrubTarget,
                isLiked = currentSong?.song?.liked == true,
                lyricsAvailable = parsedLyrics.isNotEmpty() || lyricsLoading,
                lyricsOn = lyricsOn,
                upNextOpen = upNextOpen,
                scrubberFocus = scrubberFocus,
                onScrub = { delta ->
                    interactionTick++
                    val base = scrubTarget ?: positionState.positionMs
                    val max = positionState.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                    scrubTarget = (base + delta).coerceIn(0L, max)
                    scrubCommitTick++
                },
                onSelectOnScrubber = {
                    val wasPlaying = isPlaying
                    playerConnection?.player?.togglePlayPause()
                    flash = if (wasPlaying) TvFlash.Pause else TvFlash.Play
                    flashTick++
                    interactionTick++
                },
                onOpenUpNext = {
                    upNextOpen = true
                    scope.launch {
                        delay(80)
                        runCatching { firstUpNextFocus.requestFocus() }
                    }
                },
                onToggleLike = {
                    playerConnection?.toggleLike()
                    interactionTick++
                },
                onToggleLyrics = {
                    lyricsOn = !lyricsOn
                    interactionTick++
                },
                onToggleUpNext = {
                    upNextOpen = !upNextOpen
                    interactionTick++
                },
                onMore = {
                    showMoreDialog = true
                    interactionTick++
                },
                upNext = {
                    TvUpNext(
                        upcoming = upcoming,
                        shuffle = shuffle,
                        repeatMode = repeatMode,
                        autoplay = autoplay,
                        firstCardFocus = firstUpNextFocus,
                        onJump = { mediaIndex ->
                            val handled = playerConnection?.seekToIndexWithCrossfade(mediaIndex, 0L) == true
                            if (!handled) {
                                playerConnection?.player?.apply {
                                    seekToDefaultPosition(mediaIndex)
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            interactionTick++
                        },
                        onToggleShuffle = {
                            playerConnection?.player?.shuffleModeEnabled = !shuffle
                            interactionTick++
                        },
                        onCycleRepeat = {
                            playerConnection?.player?.toggleRepeatMode()
                            interactionTick++
                        },
                        onToggleAutoplay = {
                            autoplay = !autoplay
                            interactionTick++
                        },
                    )
                },
            )
        }

        TvFlashGlyph(
            flash = flash,
            tick = flashTick,
            modifier = Modifier.align(Alignment.Center),
        )
    }

    if (showMoreDialog) {
        TvDialog(
            title = track.title,
            message = track.artist,
            onDismissRequest = { showMoreDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TvListRow(
                    title = "Full Queue",
                    leadingIcon = Icons.Rounded.QueueMusic,
                    modifier = Modifier.tvInitialFocus(),
                    onClick = {
                        showMoreDialog = false
                        showQueueDialog = true
                    },
                )
                TvListRow(
                    title = "Sleep Timer",
                    leadingIcon = Icons.Rounded.Timer,
                    onClick = {
                        showMoreDialog = false
                        showSleepTimer = true
                    },
                )
                TvListRow(
                    title = "Song Options & Info",
                    leadingIcon = Icons.Rounded.PlaylistAdd,
                    onClick = {
                        showMoreDialog = false
                        showSongActions = true
                    },
                )
            }
        }
    }

    if (showQueueDialog) {
        TvQueueDialog(
            playerConnection = playerConnection,
            onDismiss = { showQueueDialog = false },
        )
    }

    if (showSleepTimer) {
        TvSleepTimerDialog(
            playerConnection = playerConnection,
            onDismiss = { showSleepTimer = false },
        )
    }

    if (showSongActions) {
        TvSongMenu(
            track = track,
            playerConnection = playerConnection,
            database = database,
            onNavigateToDetail = onNavigateToDetail,
            onDismiss = { showSongActions = false },
        )
    }
}
