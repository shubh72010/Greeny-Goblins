package moe.rukamori.archivetune.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.auth.YouTubeLoginRepository
import moe.rukamori.archivetune.constants.AccountEmailKey
import moe.rukamori.archivetune.constants.AccountNameKey
import moe.rukamori.archivetune.constants.InnerTubeCookieKey
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.innertube.utils.hasYouTubeLoginCookie
import moe.rukamori.archivetune.ui.TvSignInDialog
import moe.rukamori.archivetune.ui.tv.auth.TvAuthServer
import moe.rukamori.archivetune.ui.tv.auth.TvRemoteStatus
import moe.rukamori.archivetune.ui.tv.components.LocalTvChrome
import moe.rukamori.archivetune.ui.tv.components.TvAmbientBackdrop
import moe.rukamori.archivetune.ui.tv.components.TvArtwork
import moe.rukamori.archivetune.ui.tv.components.TvChrome
import moe.rukamori.archivetune.ui.tv.components.TvMiniEqualizer
import moe.rukamori.archivetune.ui.tv.components.TvTabIcon
import moe.rukamori.archivetune.ui.tv.components.TvTabPill
import moe.rukamori.archivetune.ui.tv.components.tvClick
import moe.rukamori.archivetune.ui.tv.components.tvLift
import moe.rukamori.archivetune.ui.tv.components.tvPlatter
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.playTracks
import moe.rukamori.archivetune.ui.tv.dialogs.TvAccountOverviewDialog
import moe.rukamori.archivetune.ui.tv.player.TvNowPlayingScreen
import moe.rukamori.archivetune.ui.tv.screens.TvDetailScreen
import moe.rukamori.archivetune.ui.tv.screens.TvExploreScreen
import moe.rukamori.archivetune.ui.tv.screens.TvHomeScreen
import moe.rukamori.archivetune.ui.tv.screens.TvLibraryScreen
import moe.rukamori.archivetune.ui.tv.screens.TvSearchScreen
import moe.rukamori.archivetune.ui.tv.screens.TvSettingsScreen
import moe.rukamori.archivetune.ui.tv.theme.TvColors
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.ui.tv.theme.TvType
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.rememberPreference

enum class TvDestination(val label: String) {
    HOME("Home"),
    EXPLORE("Explore"),
    LIBRARY("Library"),
    SEARCH("Search"),
    SETTINGS("Settings"),
}

private data class TvDetailTarget(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val browseType: TvBrowseType,
)

@Composable
fun TvApp(
    loginRepository: YouTubeLoginRepository,
    syncUtils: SyncUtils,
    latestVersionName: () -> String,
    disableAnimations: Boolean,
    onClearUpdateBadge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()

    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val playbackState by (playerConnection?.playbackState ?: remember { kotlinx.coroutines.flow.MutableStateFlow(Player.STATE_IDLE) })
        .collectAsState()

    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val accountName by rememberPreference(AccountNameKey, "")
    val accountEmail by rememberPreference(AccountEmailKey, "")
    val isSignedIn = remember(innerTubeCookie) { hasYouTubeLoginCookie(innerTubeCookie) }

    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var currentDestination by rememberSaveable { mutableStateOf(TvDestination.HOME) }
    val detailStack = remember { mutableStateListOf<TvDetailTarget>() }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showSignInDialog by remember { mutableStateOf(false) }

    DisposableEffect(playerConnection) {
        TvAuthServer.statusProvider = {
            val meta = playerConnection?.mediaMetadata?.value
            TvRemoteStatus(
                isPlaying = playerConnection?.isPlaying?.value == true,
                title = meta?.title ?: "Not Playing",
                artist = meta?.artists?.joinToString(", ") { it.name }.orEmpty().ifBlank { "JusPlayer TV" },
                artworkUrl = meta?.thumbnailUrl,
                currentPositionMs = playerConnection?.player?.currentPosition ?: 0L,
                durationMs = playerConnection?.player?.duration ?: 0L,
            )
        }
        TvAuthServer.onPlayPauseAction = {
            scope.launch { playerConnection?.player?.togglePlayPause() }
        }
        TvAuthServer.onNextAction = {
            scope.launch { playerConnection?.seekToNext() }
        }
        TvAuthServer.onPreviousAction = {
            scope.launch { playerConnection?.seekToPrevious() }
        }
        TvAuthServer.onSeekAction = { ms ->
            scope.launch { playerConnection?.player?.seekTo(ms) }
        }
        TvAuthServer.onPlayTrackAction = { track ->
            scope.launch {
                playerConnection?.playTracks(listOf(track), 0, track.title)
                isNowPlayingOpen = true
            }
        }
        onDispose {
            TvAuthServer.statusProvider = null
            TvAuthServer.onPlayPauseAction = null
            TvAuthServer.onNextAction = null
            TvAuthServer.onPreviousAction = null
            TvAuthServer.onSeekAction = null
            TvAuthServer.onPlayTrackAction = null
        }
    }

    val navigateToDetail: (String, String, String, String?, TvBrowseType) -> Unit = { id, title, subtitle, thumb, type ->
        detailStack.add(TvDetailTarget(id, title, subtitle, thumb, type))
    }

    BackHandler(enabled = !isNowPlayingOpen && (detailStack.isNotEmpty() || currentDestination != TvDestination.HOME)) {
        when {
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
            currentDestination != TvDestination.HOME -> currentDestination = TvDestination.HOME
        }
    }

    if (showAccountDialog) {
        TvAccountOverviewDialog(
            accountName = accountName,
            accountEmail = accountEmail,
            isSignedIn = isSignedIn,
            onOpenQrSignIn = { showSignInDialog = true },
            onOpenAccountSettings = {
                detailStack.clear()
                currentDestination = TvDestination.SETTINGS
            },
            onDismiss = { showAccountDialog = false },
        )
    }

    if (showSignInDialog) {
        TvSignInDialog(
            loginRepository = loginRepository,
            onSignedIn = {
                showSignInDialog = false
                scope.launch { runCatching { syncUtils.performFullSync() } }
            },
            onDismiss = { showSignInDialog = false },
        )
    }

    val currentDetail = detailStack.lastOrNull()
    val firstTabFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstTabFocus.requestFocus() }
    }

    val chrome = remember { TvChrome() }
    val chromeEpochKey = if (isNowPlayingOpen) "np" else currentDetail?.let { "detail:${it.browseId}" } ?: currentDestination.name
    LaunchedEffect(chromeEpochKey) {
        chrome.epoch++
    }

    CompositionLocalProvider(LocalTvChrome provides chrome) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(TvColors.BackgroundGradient),
        ) {
            AnimatedContent(
                targetState = if (isNowPlayingOpen) "now_playing" else "browse",
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
                label = "tvRootSwitch",
            ) { root ->
                if (root == "now_playing") {
                    TvNowPlayingScreen(
                        onBack = { isNowPlayingOpen = false },
                        onNavigateToDetail = { id, title, subtitle, thumb, type ->
                            isNowPlayingOpen = false
                            navigateToDetail(id, title, subtitle, thumb, type)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        TvAmbientBackdrop(artworkUrl = currentMedia?.thumbnailUrl)

                        AnimatedContent(
                            targetState = currentDetail to currentDestination,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "tvPageSwitch",
                        ) { (detail, dest) ->
                            if (detail != null) {
                                TvDetailScreen(
                                    browseId = detail.browseId,
                                    title = detail.title,
                                    subtitle = detail.subtitle,
                                    thumbnailUrl = detail.thumbnailUrl,
                                    browseType = detail.browseType,
                                    onNavigateToDetail = navigateToDetail,
                                    onNavigateToNowPlaying = { isNowPlayingOpen = true },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                when (dest) {
                                    TvDestination.HOME -> TvHomeScreen(
                                        onNavigateToDetail = navigateToDetail,
                                        onNavigateToNowPlaying = { isNowPlayingOpen = true },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TvDestination.EXPLORE -> TvExploreScreen(
                                        onNavigateToDetail = navigateToDetail,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TvDestination.LIBRARY -> TvLibraryScreen(
                                        onNavigateToDetail = navigateToDetail,
                                        onNavigateToNowPlaying = { isNowPlayingOpen = true },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TvDestination.SEARCH -> TvSearchScreen(
                                        onNavigateToDetail = navigateToDetail,
                                        onNavigateToNowPlaying = { isNowPlayingOpen = true },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TvDestination.SETTINGS -> TvSettingsScreen(
                                        latestVersionName = latestVersionName,
                                        disableAnimations = disableAnimations,
                                        onClearUpdateBadge = onClearUpdateBadge,
                                        onExitToTopBar = { currentDestination = TvDestination.HOME },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }

                        TvTopBar(
                            currentDestination = currentDestination,
                            inDetail = currentDetail != null,
                            accountName = if (isSignedIn) accountName else "Account",
                            isSignedIn = isSignedIn,
                            currentTrackTitle = currentMedia?.title,
                            currentArtworkUrl = currentMedia?.thumbnailUrl,
                            isPlaying = isPlaying || playbackState == Player.STATE_BUFFERING,
                            scrolled = chrome.contentScrolled,
                            firstTabFocus = firstTabFocus,
                            onSelectDestination = { dest ->
                                detailStack.clear()
                                currentDestination = dest
                            },
                            onAccountClick = { showAccountDialog = true },
                            onNowPlayingClick = { isNowPlayingOpen = true },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.TvTopBar(
    currentDestination: TvDestination,
    inDetail: Boolean,
    accountName: String,
    isSignedIn: Boolean,
    currentTrackTitle: String?,
    currentArtworkUrl: String?,
    isPlaying: Boolean,
    scrolled: Boolean,
    firstTabFocus: FocusRequester,
    onSelectDestination: (TvDestination) -> Unit,
    onAccountClick: () -> Unit,
    onNowPlayingClick: () -> Unit,
) {
    val barBrush = remember {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.72f),
            0.7f to Color.Black.copy(alpha = 0.34f),
            1f to Color.Transparent,
        )
    }

    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .background(if (scrolled) barBrush else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
            .padding(
                start = TvDimensions.SafeMarginHorizontal,
                end = TvDimensions.SafeMarginHorizontal,
                top = 18.dp,
                bottom = 14.dp,
            ),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clip(CircleShape)
                .background(TvGlass.Bar)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.about_appbar),
                contentDescription = "JusPlayer",
                tint = Color.Unspecified,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .size(20.dp),
            )
            TvAccountButton(
                label = accountName.ifBlank { "Account" },
                isSignedIn = isSignedIn,
                onClick = onAccountClick,
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .clip(CircleShape)
                .background(TvGlass.Bar)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val primaryTabs = listOf(TvDestination.HOME, TvDestination.EXPLORE, TvDestination.LIBRARY)
            primaryTabs.forEachIndexed { idx, dest ->
                TvTabPill(
                    label = dest.label,
                    selected = !inDetail && currentDestination == dest,
                    onClick = { onSelectDestination(dest) },
                    modifier = if (idx == 0) Modifier.focusRequester(firstTabFocus) else Modifier,
                )
            }
            TvTabIcon(
                icon = Icons.Rounded.Search,
                contentDescription = TvDestination.SEARCH.label,
                selected = !inDetail && currentDestination == TvDestination.SEARCH,
                onClick = { onSelectDestination(TvDestination.SEARCH) },
            )
            TvTabIcon(
                icon = Icons.Rounded.Settings,
                contentDescription = TvDestination.SETTINGS.label,
                selected = !inDetail && currentDestination == TvDestination.SETTINGS,
                onClick = { onSelectDestination(TvDestination.SETTINGS) },
            )
        }

        TvNowPlayingPill(
            title = currentTrackTitle,
            artworkUrl = currentArtworkUrl,
            isPlaying = isPlaying,
            onClick = onNowPlayingClick,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun TvAccountButton(
    label: String,
    isSignedIn: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier = Modifier
            .height(29.dp)
            .tvLift(interaction, CircleShape, focusedScale = 1f, elevation = 0.dp)
            .tvPlatter(interaction, resting = Color.Transparent)
            .tvClick(interaction, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.AccountCircle,
            contentDescription = "Account",
            tint = when {
                focused -> TvGlass.OnPlatter
                isSignedIn -> TvGlass.Accent
                else -> TvGlass.TextSecondary
            },
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = TvType.Tab,
            color = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 110.dp),
        )
    }
}

@Composable
private fun TvNowPlayingPill(
    title: String?,
    artworkUrl: String?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier = modifier
            .height(35.dp)
            .tvLift(interaction, CircleShape, focusedScale = 1.04f, elevation = 6.dp)
            .tvPlatter(interaction, resting = TvGlass.Bar)
            .tvClick(interaction, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null) {
            TvArtwork(
                url = artworkUrl,
                px = 96,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = TvType.Caption.copy(fontSize = 12.sp, fontWeight = FontWeight.W600),
                color = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
            TvMiniEqualizer(
                isPlaying = isPlaying,
                barColor = if (focused) TvGlass.OnPlatter else TvGlass.AppleRed,
                maxHeight = 11.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = "Now Playing",
                tint = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "Now Playing",
                style = TvType.Caption.copy(fontWeight = FontWeight.W600),
                color = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
            )
        }
    }
}
