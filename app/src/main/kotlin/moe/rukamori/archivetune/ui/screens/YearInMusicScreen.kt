/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens

import android.content.Intent
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.db.entities.Album
import moe.rukamori.archivetune.db.entities.Artist
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongWithStats
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.menu.ArtistMenu
import moe.rukamori.archivetune.ui.menu.SongMenu
import moe.rukamori.archivetune.ui.theme.heroNumber
import moe.rukamori.archivetune.ui.utils.ThumbnailShapeKind
import moe.rukamori.archivetune.ui.utils.rememberThumbnailShape
import moe.rukamori.archivetune.utils.ComposeToImage
import moe.rukamori.archivetune.utils.joinByBullet
import moe.rukamori.archivetune.utils.makeTimeString
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.viewmodels.YearInMusicUiState
import moe.rukamori.archivetune.viewmodels.YearInMusicViewModel
import java.text.NumberFormat
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// 2026 Wrapped palette — reference system: saturated orange field, ink black,
// huge condensed numerals, tracked micro-labels, pixel heat blocks, yellow pill.
private val WrappedOrange = Color(0xFFE85002)
private val WrappedYellow = Color(0xFFF16001)
private val WrappedBlack = Color(0xFF000000)
private val WrappedInkSoft = Color(0xFF333333)
private val WrappedCream = Color(0xFFF9F9F9)

// User-supplied brand palette only: Dark Gray -> Gray -> branding gradient
// (#C10801, #F16001) -> Branding orange #E85002.
private val HeatRamp =
    listOf(
        Color(0xFF333333),
        Color(0xFF646464),
        Color(0xFFC10801),
        Color(0xFFF16001),
        Color(0xFFE85002),
        Color(0xFFD9C3AB),
    )

@Composable
fun YearInMusicScreen(
    navController: NavController,
    initialYear: Int? = null,
    viewModel: YearInMusicViewModel = hiltViewModel(),
) {
    YearInMusicRoute(
        navController = navController,
        viewModel = viewModel,
        initialYear = initialYear,
    )
}

@Composable
private fun YearInMusicRoute(
    navController: NavController,
    viewModel: YearInMusicViewModel,
    initialYear: Int?,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialYear) {
        if (initialYear != null) {
            viewModel.selectYear(initialYear)
        }
    }

    YearInMusicRecapScreen(
        navController = navController,
        uiState = uiState,
    )
}

@Composable
private fun YearInMusicRecapScreen(
    navController: NavController,
    uiState: YearInMusicUiState,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val content = uiState as YearInMusicUiState.Content
    val (disableBlur) = rememberPreference(DisableBlurKey, true)

    var isGeneratingImage by remember { mutableStateOf(false) }
    var isShareCaptureMode by remember { mutableStateOf(false) }
    var currentCardBounds by remember { mutableStateOf<Rect?>(null) }
    var currentPage by remember { mutableIntStateOf(0) }

    // One shared drift clock for every card: blobs read the same global time,
    // so leaving and returning to a page never snaps them back. Ping-pong
    // (Reverse) keeps the loop seamless instead of jumping at the wrap.
    val driftTransition = rememberInfiniteTransition(label = "wrappedDrift")
    val driftProgress by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "wrappedDriftTime",
    )
    val driftTime = driftProgress * (2 * Math.PI).toFloat()

    val cards = rememberYearInMusicCards(content)
    val canShare by remember(content, isShareCaptureMode, cards) {
        derivedStateOf { content.hasData && !isShareCaptureMode && cards.getOrNull(currentPage) != null }
    }

    LaunchedEffect(content.selectedYear) {
        currentPage = 0
    }

    LaunchedEffect(cards) {
        if (currentPage > cards.lastIndex) {
            currentPage = cards.lastIndex.coerceAtLeast(0)
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(WrappedBlack),
    ) {
        RecapBackdrop(
            enabled = !disableBlur && !isShareCaptureMode,
            modifier = Modifier.fillMaxSize(),
        )

        RecapCardStage(
            cards = cards,
            currentPage = currentPage,
            onPageChange = { currentPage = it },
            driftTime = driftTime,
            isShareCaptureMode = isShareCaptureMode,
            onCardBoundsChanged = { currentCardBounds = it },
            onTopSongLongClick = { song ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menuState.show {
                    SongMenu(
                        originalSong = song,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }
            },
            onTopArtistLongClick = { artist ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menuState.show {
                    ArtistMenu(
                        originalArtist = artist,
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss,
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (canShare) {
            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                RecapShareButton(
                    isGenerating = isGeneratingImage,
                    onClick = {
                        if (isGeneratingImage) return@RecapShareButton
                        isGeneratingImage = true
                        coroutineScope.launch {
                            try {
                                isShareCaptureMode = true
                                awaitNextPreDraw(view)
                                awaitNextPreDraw(view)

                                val raw =
                                    ComposeToImage.captureViewBitmap(
                                        view = view,
                                        backgroundColor = WrappedBlack.toArgb(),
                                    )
                                val bounds = currentCardBounds
                                val cardBitmap =
                                    if (bounds != null && bounds.width > 0f && bounds.height > 0f) {
                                        ComposeToImage.cropBitmap(
                                            source = raw,
                                            left = bounds.left.toInt().coerceAtLeast(0),
                                            top = bounds.top.toInt().coerceAtLeast(0),
                                            width = bounds.width.toInt().coerceAtLeast(1),
                                            height = bounds.height.toInt().coerceAtLeast(1),
                                        )
                                    } else {
                                        raw
                                    }
                                val fitted =
                                    ComposeToImage.fitBitmap(
                                        source = cardBitmap,
                                        targetWidth = 1080,
                                        targetHeight = 1920,
                                        backgroundColor = WrappedBlack.toArgb(),
                                    )
                                val uri =
                                    ComposeToImage.saveBitmapAsFile(
                                        context = context,
                                        bitmap = fitted,
                                        fileName = "JusPlayer_Wrapped_${content.selectedYear}_${currentPage + 1}",
                                    )
                                val shareIntent =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                context.startActivity(
                                    Intent.createChooser(
                                        shareIntent,
                                        context.getString(R.string.share_summary),
                                    ),
                                )
                            } finally {
                                isShareCaptureMode = false
                                isGeneratingImage = false
                            }
                        }
                    },
                    modifier =
                        Modifier
                            .windowInsetsPadding(
                                LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                            ).padding(end = 16.dp, bottom = 16.dp)
                            .widthIn(max = 168.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberYearInMusicCards(content: YearInMusicUiState.Content): List<YearInMusicRecapCard> {
    val introLabel = stringResource(R.string.year_in_music_recap)
    val totalsLabel = stringResource(R.string.total_listening_time)
    val topTrackLabel = stringResource(R.string.year_in_music_top_track)
    val artistsLabel = stringResource(R.string.year_in_music_ranked_artists)
    val albumsLabel = stringResource(R.string.year_in_music_ranked_albums)
    val summaryLabel = stringResource(R.string.share_summary)
    val emptyLabel = stringResource(R.string.no_listening_data)

    return remember(
        content.selectedYear,
        content.totalListeningTime,
        content.totalSongsPlayed,
        content.topSongsStats,
        content.topSongs,
        content.topArtists,
        content.topAlbums,
        content.monthlyPlayTime,
        content.peakHour,
        introLabel,
        totalsLabel,
        topTrackLabel,
        artistsLabel,
        albumsLabel,
        summaryLabel,
        emptyLabel,
    ) {
        if (!content.hasData) {
            listOf(YearInMusicRecapCard.Empty(content.selectedYear, emptyLabel))
        } else {
            buildList {
                add(
                    YearInMusicRecapCard.Intro(
                        year = content.selectedYear,
                        totalListeningTime = content.totalListeningTime,
                        totalSongsPlayed = content.totalSongsPlayed,
                        monthlyPlayTime = content.monthlyPlayTime,
                        label = introLabel,
                    ),
                )
                add(
                    YearInMusicRecapCard.Totals(
                        totalListeningTime = content.totalListeningTime,
                        totalSongsPlayed = content.totalSongsPlayed,
                        monthlyPlayTime = content.monthlyPlayTime,
                        peakHour = content.peakHour,
                        topSong = content.topSongsStats.firstOrNull(),
                        topArtist = content.topArtists.firstOrNull(),
                        label = totalsLabel,
                    ),
                )
                content.topSongsStats.firstOrNull()?.let { topSong ->
                    add(
                        YearInMusicRecapCard.TopSong(
                            song = topSong,
                            originalSong = content.topSongs.firstOrNull { it.id == topSong.id } ?: content.topSongs.firstOrNull(),
                            totalListeningTime = content.totalListeningTime,
                            label = topTrackLabel,
                        ),
                    )
                }
                if (content.topArtists.isNotEmpty()) {
                    add(
                        YearInMusicRecapCard.RankedArtists(
                            artists = content.topArtists,
                            label = artistsLabel,
                        ),
                    )
                }
                if (content.topAlbums.isNotEmpty()) {
                    add(
                        YearInMusicRecapCard.RankedAlbums(
                            albums = content.topAlbums,
                            label = albumsLabel,
                        ),
                    )
                }
                add(
                    YearInMusicRecapCard.Summary(
                        year = content.selectedYear,
                        totalListeningTime = content.totalListeningTime,
                        totalSongsPlayed = content.totalSongsPlayed,
                        monthlyPlayTime = content.monthlyPlayTime,
                        peakHour = content.peakHour,
                        topSongs = content.topSongsStats,
                        topArtists = content.topArtists,
                        topAlbums = content.topAlbums,
                        label = summaryLabel,
                    ),
                )
            }
        }
    }
}

/**
 * Fixed stage: the screen/background never moves. Only the card content
 * animates (AnimatedContent fade+rise) and the blobs drift/morph to the next
 * card's palette underneath. Swipe left/right or tap to change card.
 */
@Composable
private fun RecapCardStage(
    cards: List<YearInMusicRecapCard>,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    driftTime: Float,
    isShareCaptureMode: Boolean,
    onCardBoundsChanged: (Rect) -> Unit,
    onTopSongLongClick: (Song) -> Unit,
    onTopArtistLongClick: (Artist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCard = cards.getOrNull(currentPage)
    if (currentCard == null) {
        Box(modifier = modifier.fillMaxSize())
        return
    }

    // Blob morph: animate a blend factor from the previous card's blobs to the
    // current card's; the ambient draws lerped positions/colours.
    val blend = remember { Animatable(1f) }
    var previousCard by remember { mutableStateOf<YearInMusicRecapCard?>(null) }
    LaunchedEffect(currentCard) {
        if (previousCard != null && previousCard != currentCard) {
            blend.snapTo(0f)
            blend.animateTo(1f, tween(durationMillis = 500))
        }
        previousCard = currentCard
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .padding(vertical = if (isShareCaptureMode) 14.dp else 0.dp)
                .pointerInput(currentCard, isShareCaptureMode) {
                if (isShareCaptureMode) return@pointerInput
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val threshold = 90.dp.toPx()
                        when {
                            totalDrag < -threshold && currentPage < cards.lastIndex ->
                                onPageChange(currentPage + 1)
                            totalDrag > threshold && currentPage > 0 ->
                                onPageChange(currentPage - 1)
                        }
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f },
                ) { _, dragAmount ->
                    totalDrag += dragAmount
                }
            }.onGloballyPositioned { coordinates ->
                onCardBoundsChanged(coordinates.boundsInRoot())
            },
    ) {
        WrappedAmbientBackground(
            card = currentCard,
            previousCard = previousCard,
            blend = if (isShareCaptureMode) 1f else blend.value,
            time = driftTime,
            animate = !isShareCaptureMode,
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedContent(
            targetState = currentCard,
            transitionSpec = {
                if (isShareCaptureMode) {
                    androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                } else {
                    (fadeIn(tween(durationMillis = 350)) + slideInVertically(tween(durationMillis = 350)) { it / 14 }) togetherWith
                        (fadeOut(tween(durationMillis = 250)) + slideOutVertically(tween(durationMillis = 250)) { -it / 18 })
                }
            },
            label = "wrappedCardContent",
            modifier = Modifier.fillMaxSize(),
        ) { card ->
            val page = cards.indexOfFirst { it.id == card.id }.coerceAtLeast(0)
            val canAdvance = !isShareCaptureMode && page == currentPage && page < cards.lastIndex
            RecapCardFrame(
                card = card,
                page = page,
                pageCount = cards.size,
                showProgress = !isShareCaptureMode,
                applySafeContentInsets = !isShareCaptureMode,
                onCardClick = {
                    if (canAdvance) onPageChange(page + 1)
                },
                canAdvance = canAdvance,
                onTopSongLongClick = onTopSongLongClick,
                onTopArtistLongClick = onTopArtistLongClick,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun RecapCardFrame(
    card: YearInMusicRecapCard,
    page: Int,
    pageCount: Int,
    showProgress: Boolean,
    applySafeContentInsets: Boolean,
    onCardClick: () -> Unit,
    canAdvance: Boolean,
    onTopSongLongClick: (Song) -> Unit,
    onTopArtistLongClick: (Artist) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .clickable(enabled = canAdvance, onClick = onCardClick),
    ) {
        // Background/ambient lives in RecapCardStage (stationary); this frame
        // is content only, so AnimatedContent moves text, never the screen.
        when (card) {
            is YearInMusicRecapCard.Empty ->
                EmptyRecapCard(card, applySafeContentInsets)
            is YearInMusicRecapCard.Intro ->
                IntroRecapCard(card, applySafeContentInsets)
            is YearInMusicRecapCard.Totals ->
                TotalsRecapCard(card, applySafeContentInsets)
            is YearInMusicRecapCard.TopSong ->
                TopSongRecapCard(
                    card = card,
                    applySafeContentInsets = applySafeContentInsets,
                    onClick = onCardClick,
                    onLongClick = { card.originalSong?.let(onTopSongLongClick) },
                )
            is YearInMusicRecapCard.RankedArtists ->
                RankedArtistsRecapCard(card, applySafeContentInsets, onTopArtistLongClick)
            is YearInMusicRecapCard.RankedAlbums ->
                RankedAlbumsRecapCard(card, applySafeContentInsets)
            is YearInMusicRecapCard.Summary ->
                SummaryRecapCard(card, applySafeContentInsets)
        }

        if (showProgress && pageCount > 1) {
            ProgressSegments(
                current = page,
                count = pageCount,
                onDark = false,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
            )
        }
    }
}

// ---------- 2026 Wrapped cards ----------

@Composable
private fun EmptyRecapCard(
    card: YearInMusicRecapCard.Empty,
    applySafeContentInsets: Boolean,
) {
    WrappedColumn(applySafeContentInsets, Arrangement.Center) {
        Eyebrow(stringResource(R.string.year_in_music_eyebrow), WrappedOrange)
        Spacer(Modifier.height(16.dp))
        FitHeroText(
            text = card.year.toString(),
            baseSize = 120.sp,
            color = WrappedCream,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.year_in_music_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            color = WrappedCream,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.year_in_music_empty_subtitle, card.year),
            style = MaterialTheme.typography.bodyMedium,
            color = WrappedCream.copy(alpha = 0.64f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun IntroRecapCard(
    card: YearInMusicRecapCard.Intro,
    applySafeContentInsets: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (applySafeContentInsets) 88.dp else 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Spacer(Modifier.height(28.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArchiveTuneBrand(contentColor = WrappedCream)
                Eyebrow(stringResource(R.string.year_in_music_eyebrow), WrappedCream.copy(alpha = 0.62f))
            }
            Spacer(Modifier.height(36.dp))
            FitHeroText(
                text = card.year.toString(),
                baseSize = 132.sp,
                color = WrappedOrange,
            )
            FitHeroText(
                text = stringResource(R.string.year_in_music_wrapped_word),
                baseSize = 112.sp,
                color = WrappedCream,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Eyebrow(stringResource(R.string.year_in_music_year_months), WrappedCream.copy(alpha = 0.62f))
            Heatmap(monthlyPlayTime = card.monthlyPlayTime, rows = 4, cellHeight = 26.dp)
            Text(
                text = stringResource(R.string.year_in_music_intro_details),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = WrappedCream.copy(alpha = 0.72f),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(WrappedOrange)
                        .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.year_in_music_swipe_begin).uppercase() + "  →",
                    style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.5.sp),
                    fontWeight = FontWeight.Black,
                    color = WrappedCream,
                )
            }
        }
    }
}

@Composable
private fun TotalsRecapCard(
    card: YearInMusicRecapCard.Totals,
    applySafeContentInsets: Boolean,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (applySafeContentInsets) 88.dp else 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Spacer(Modifier.height(28.dp))
                Eyebrow(stringResource(R.string.year_in_music_personal_stats), WrappedYellow)
                val minutes = formatListeningMinutes(card.totalListeningTime)
                FitHeroText(
                    text = minutes,
                    baseSize = 124.sp,
                    color = WrappedCream,
                )
                Eyebrow(stringResource(R.string.year_in_music_minutes_listened), WrappedOrange)
                Text(
                    text = makeTimeString(card.totalListeningTime),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Light),
                    color = WrappedCream.copy(alpha = 0.82f),
                )
            }

            Column {
                HairlineRow(stringResource(R.string.year_in_music_plays_label), formatCount(card.totalSongsPlayed))
                HairlineRow(
                    stringResource(R.string.year_in_music_peak_hour),
                    card.peakHour?.let { "%02d:00".format(it) } ?: "—",
                )
                card.topSong?.let { HairlineRow(stringResource(R.string.year_in_music_top_track), it.title) }
                card.topArtist?.let { HairlineRow(stringResource(R.string.top_artists), it.artist.name) }
                Spacer(Modifier.height(16.dp))
                Heatmap(monthlyPlayTime = card.monthlyPlayTime, rows = 3, cellHeight = 18.dp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopSongRecapCard(
    card: YearInMusicRecapCard.TopSong,
    applySafeContentInsets: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val imageModel = rememberShareSafeImageRequest(card.song.thumbnailUrl)
    val topTime = card.song.timeListened ?: 0L
    val sharePercent =
        if (card.totalListeningTime > 0) {
            (topTime * 100L / card.totalListeningTime).coerceIn(0, 100)
        } else {
            0L
        }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier),
    ) {
    // Artwork capped at 34% of card height so title + stats always fit.
    val artSize = minOf(228.dp, maxHeight * 0.34f)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (applySafeContentInsets) 88.dp else 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(28.dp))
            Eyebrow(stringResource(R.string.year_in_music_top_track), WrappedCream.copy(alpha = 0.75f))
            Text(
                text = card.song.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = WrappedCream,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = card.originalSong?.artists?.joinToString(", ") { it.name }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = WrappedCream.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AsyncImage(
            model = imageModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(artSize)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, WrappedCream.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
        )

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                ThinStat(
                    value = formatCount(card.song.songCountListened.toLong()),
                    label = stringResource(R.string.year_in_music_plays_label),
                    modifier = Modifier.weight(1f),
                )
                ThinStat(
                    value = makeTimeString(card.song.timeListened),
                    label = stringResource(R.string.year_in_music_minutes_label),
                    modifier = Modifier.weight(1f),
                )
                ThinStat(
                    value = "$sharePercent%",
                    label = stringResource(R.string.year_in_music_of_your_year),
                    modifier = Modifier.weight(1f),
                )
            }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(999.dp))
                        .background(WrappedCream)
                        .padding(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.year_in_music_top_pick),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = WrappedBlack,
                )
            }
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RankedArtistsRecapCard(
    card: YearInMusicRecapCard.RankedArtists,
    applySafeContentInsets: Boolean,
    onArtistLongClick: (Artist) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (applySafeContentInsets) 88.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.height(28.dp))
            Eyebrow(stringResource(R.string.top_artists), WrappedOrange)
            FitHeroText(
                text = stringResource(R.string.year_in_music_ranked_artists).uppercase(),
                baseSize = 54.sp,
                color = WrappedCream,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            card.artists.forEachIndexed { index, artist ->
              Column {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(onClick = {}, onLongClick = { onArtistLongClick(artist) })
                            .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Reference 1 (left card): ghost numerals behind the value.
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.heroNumber.copy(fontSize = 40.sp, lineHeight = 40.sp),
                        color = WrappedCream.copy(alpha = 0.22f),
                    )
                    AsyncImage(
                        model = rememberShareSafeImageRequest(artist.artist.thumbnailUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(44.dp)
                                .clip(rememberThumbnailShape(ThumbnailShapeKind.ARTIST, 0f, artist.id)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.artist.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = WrappedCream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = pluralStringResource(R.plurals.n_time, artist.songCount, artist.songCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = WrappedCream.copy(alpha = 0.55f),
                        )
                    }
                    Text(
                        text = makeTimeString(artist.timeListened?.toLong()),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Light),
                        color = WrappedYellow,
                    )
                }
                Hairline()
              }
            }
        }
    }
}

@Composable
private fun RankedAlbumsRecapCard(
    card: YearInMusicRecapCard.RankedAlbums,
    applySafeContentInsets: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (applySafeContentInsets) 88.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.height(28.dp))
            Eyebrow(stringResource(R.string.albums), WrappedYellow)
            FitHeroText(
                text = stringResource(R.string.year_in_music_ranked_albums).uppercase(),
                baseSize = 54.sp,
                color = WrappedCream,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            card.albums.forEachIndexed { index, album ->
              Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.heroNumber.copy(fontSize = 40.sp, lineHeight = 40.sp),
                        color = WrappedCream.copy(alpha = 0.22f),
                    )
                    AsyncImage(
                        model = rememberShareSafeImageRequest(album.thumbnailUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = album.album.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = WrappedCream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = album.artists.take(2).joinToString(" / ") { it.name },
                            style = MaterialTheme.typography.labelSmall,
                            color = WrappedCream.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = makeTimeString(album.timeListened),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Light),
                        color = WrappedOrange,
                    )
                }
                Hairline()
              }
            }
        }
    }
}

@Composable
private fun SummaryRecapCard(
    card: YearInMusicRecapCard.Summary,
    applySafeContentInsets: Boolean,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                .padding(start = 16.dp, end = 16.dp, top = if (applySafeContentInsets) 48.dp else 16.dp, bottom = if (applySafeContentInsets) 88.dp else 16.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
                    .background(WrappedBlack.copy(alpha = 0.72f))
                    .border(1.dp, WrappedCream.copy(alpha = 0.16f), RoundedCornerShape(28.dp))
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Eyebrow(stringResource(R.string.year_in_music_personal_stats), WrappedYellow)
                FitHeroText(
                    text = "${card.year} ${stringResource(R.string.year_in_music_wrapped_word)}",
                    baseSize = 44.sp,
                    color = WrappedCream,
                )
                val minutes = formatListeningMinutes(card.totalListeningTime)
                FitHeroText(
                    text = minutes,
                    baseSize = 104.sp,
                    color = WrappedCream,
                )
                Eyebrow(stringResource(R.string.year_in_music_minutes_listened), WrappedOrange)
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                ThinStat(formatCount(card.totalSongsPlayed), stringResource(R.string.year_in_music_plays_label), Modifier.weight(1f))
                ThinStat(card.peakHour?.let { "%02d:00".format(it) } ?: "—", stringResource(R.string.year_in_music_peak_hour), Modifier.weight(1f))
                ThinStat(card.topArtists.size.toString(), stringResource(R.string.top_artists), Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow(stringResource(R.string.top_artists), WrappedOrange)
                    card.topArtists.take(5).forEachIndexed { index, artist ->
                        SummaryLine(index + 1, artist.artist.name)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow(stringResource(R.string.top_songs), WrappedYellow)
                    card.topSongs.take(5).forEachIndexed { index, song ->
                        SummaryLine(index + 1, song.title)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heatmap(monthlyPlayTime = card.monthlyPlayTime, rows = 3, cellHeight = 16.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArchiveTuneBrand(contentColor = WrappedCream)
                    Text(
                        text = joinByBullet(
                            stringResource(R.string.app_name),
                            card.year.toString(),
                        ).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                        color = WrappedCream.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

// ---------- Shared 2026 primitives ----------

@Composable
private fun WrappedColumn(
    applySafeContentInsets: Boolean,
    verticalArrangement: Arrangement.Vertical,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (applySafeContentInsets) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (applySafeContentInsets) 88.dp else 20.dp),
        verticalArrangement = verticalArrangement,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/**
 * Giant hero numeral/title that scales down to fit the available width on any
 * screen (Poppins is wide — fixed sp overflows on narrow phones). One linear
 * measure pass: glyph widths scale ~linearly with font size for a single line.
 */
@Composable
private fun FitHeroText(
    text: String,
    baseSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val baseStyle =
            MaterialTheme.typography.heroNumber.copy(fontSize = baseSize, lineHeight = baseSize * 0.92f)
        val measured =
            remember(text, baseSize, baseStyle) {
                measurer.measure(AnnotatedString(text), baseStyle, constraints = Constraints(), maxLines = 1)
            }
        val availablePx = with(density) { maxWidth.toPx() }
        val scale =
            if (measured.size.width > 0) (availablePx / measured.size.width).coerceIn(0.3f, 1f) else 1f
        val fittedSize = baseSize * scale
        Text(
            text = text,
            style = baseStyle.copy(fontSize = fittedSize, lineHeight = fittedSize * 0.92f),
            color = color,
            maxLines = 1,
            softWrap = false,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private data class WrappedBlob(
    val color: Color,
    val centerX: Float,
    val centerY: Float,
    val radius: Float,
    val ampX: Float,
    val ampY: Float,
    val speed: Float,
    val phase: Float,
    val pulseSpeed: Float,
    val pulsePhase: Float,
    val alpha: Float,
)

/**
 * Seeded blob set for a card. Colours come only from the user-supplied brand
 * palette image: Primary #000000 base; blobs from Branding orange #E85002 and
 * the branding gradient #C10801 / #F16001 / #D9C3AB, rotated per card type.
 * Positions/speeds/phases are seeded by card id (stable, different per card).
 */
@Composable
private fun rememberWrappedBlobs(card: YearInMusicRecapCard): List<WrappedBlob> {
    val palette =
        when (card) {
            is YearInMusicRecapCard.Intro -> listOf(Color(0xFFE85002), Color(0xFFF16001), Color(0xFFD9C3AB))
            is YearInMusicRecapCard.Totals -> listOf(Color(0xFFC10801), Color(0xFFE85002), Color(0xFFF16001))
            is YearInMusicRecapCard.TopSong -> listOf(Color(0xFFF16001), Color(0xFFC10801), Color(0xFFD9C3AB))
            is YearInMusicRecapCard.RankedArtists -> listOf(Color(0xFFE85002), Color(0xFFC10801), Color(0xFFF16001))
            is YearInMusicRecapCard.RankedAlbums -> listOf(Color(0xFFC10801), Color(0xFFF16001), Color(0xFFE85002))
            is YearInMusicRecapCard.Summary -> listOf(Color(0xFFE85002), Color(0xFFF16001), Color(0xFFC10801))
            is YearInMusicRecapCard.Empty -> listOf(Color(0xFFF16001), Color(0xFFE85002), Color(0xFFD9C3AB))
        }
    return remember(card.id) {
        val random = Random(card.id.hashCode().toLong())
        // Distant: small blooms anchored near edges/corners, clear of centre copy.
        val anchors =
            listOf(
                0.88f to 0.04f,
                0.06f to 0.32f,
                0.94f to 0.64f,
                0.10f to 0.92f,
                0.52f to -0.04f,
            )
        anchors.mapIndexed { index, anchor ->
            WrappedBlob(
                color = palette[index % palette.size],
                centerX = (anchor.first + random.nextFloatRange(-0.05f, 0.05f)).coerceIn(0.0f, 1.0f),
                centerY = (anchor.second + random.nextFloatRange(-0.04f, 0.04f)).coerceIn(0.0f, 1.0f),
                radius = random.nextFloatRange(0.18f, 0.34f),
                ampX = random.nextFloatRange(0.03f, 0.07f),
                ampY = random.nextFloatRange(0.02f, 0.045f),
                speed = random.nextFloatRange(0.8f, 1.9f),
                phase = random.nextFloatRange(0f, 6.2832f),
                pulseSpeed = random.nextFloatRange(0.6f, 1.6f),
                pulsePhase = random.nextFloatRange(0f, 6.2832f),
                alpha = random.nextFloatRange(0.35f, 0.62f),
            )
        }
    }
}

/**
 * Onboarding-style living glow (soft light blooms + bottom scrim) with a
 * different palette per card and per-card randomised drift (positions are
 * jittered anchors, speeds/phases from a seed of the card id — stable across
 * recomposition, different on every screen). Static phase when [animate] is
 * false (share capture), matching the onboarding startup-cover trick.
 */
@Composable
private fun WrappedAmbientBackground(
    card: YearInMusicRecapCard,
    previousCard: YearInMusicRecapCard?,
    blend: Float,
    time: Float,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val currentBlobs = rememberWrappedBlobs(card)
    val previousBlobs = previousCard?.let { rememberWrappedBlobs(it) }
    val morphing = previousBlobs != null && previousCard?.id != card.id && blend < 1f
    fun blendedFloat(from: Float, to: Float): Float = from + (to - from) * blend
    val drawBlobs =
        currentBlobs.indices.map { index ->
            val current = currentBlobs[index]
            val previous = if (morphing) previousBlobs?.getOrNull(index) else null
            if (previous == null) {
                current
            } else {
                WrappedBlob(
                    color = lerp(previous.color, current.color, blend),
                    centerX = blendedFloat(previous.centerX, current.centerX),
                    centerY = blendedFloat(previous.centerY, current.centerY),
                    radius = blendedFloat(previous.radius, current.radius),
                    ampX = blendedFloat(previous.ampX, current.ampX),
                    ampY = blendedFloat(previous.ampY, current.ampY),
                    speed = blendedFloat(previous.speed, current.speed),
                    phase = blendedFloat(previous.phase, current.phase),
                    pulseSpeed = blendedFloat(previous.pulseSpeed, current.pulseSpeed),
                    pulsePhase = blendedFloat(previous.pulsePhase, current.pulsePhase),
                    alpha = blendedFloat(previous.alpha, current.alpha),
                )
            }
        }

    // Stationary stage background: base is a dark tint of the lead brand
    // colour, lerped from the previous card while morphing so the screen
    // itself never moves — only blobs and content transition.
    val currentLead = currentBlobs.first().color
    val previousLead = previousBlobs?.firstOrNull()?.color
    val lead = if (morphing && previousLead != null) lerp(previousLead, currentLead, blend) else currentLead
    val tintedBase =
        Color(
            red = lead.red * 0.16f,
            green = lead.green * 0.16f,
            blue = lead.blue * 0.16f,
            alpha = 1f,
        )
    val drawTime = if (animate) time else 2.1f

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(tintedBase)
        val maxDim = maxOf(size.width, size.height)
        drawBlobs.forEach { blob ->
            val center =
                Offset(
                    (blob.centerX + sin(drawTime * blob.speed + blob.phase) * blob.ampX) * size.width,
                    (blob.centerY + cos(drawTime * blob.speed + blob.phase) * blob.ampY) * size.height,
                )
            val pulse = 0.92f + 0.08f * sin(drawTime * blob.pulseSpeed + blob.pulsePhase)
            val radius = blob.radius * maxDim * (1f + 0.07f * sin(drawTime * blob.pulseSpeed + blob.pulsePhase))
            val a = blob.alpha * pulse
            drawCircle(
                brush =
                    Brush.radialGradient(
                        0f to blob.color.copy(alpha = a),
                        0.55f to blob.color.copy(alpha = a * 0.55f),
                        1f to Color.Transparent,
                        center = center,
                        radius = radius,
                    ),
                radius = radius,
                center = center,
            )
        }
        // Darken the bottom so body copy stays legible over the glow.
        drawRect(
            brush =
                Brush.verticalGradient(
                    0.55f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.45f),
                ),
        )
    }
}

private fun Random.nextFloatRange(from: Float, until: Float): Float = from + nextFloat() * (until - from)

@Composable
private fun Eyebrow(
    text: String,
    color: Color,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
        fontWeight = FontWeight.Bold,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Hairline() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(WrappedCream.copy(alpha = 0.14f)),
    )
}

@Composable
private fun HairlineRow(
    label: String,
    value: String,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                color = WrappedCream.copy(alpha = 0.62f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Light),
                color = WrappedCream,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f, fill = false).padding(start = 16.dp),
            )
        }
        Hairline()
    }
}

@Composable
private fun ThinStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Light),
            color = WrappedCream,
            maxLines = 1,
        )
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
            color = WrappedCream.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SummaryLine(
    rank: Int,
    name: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black,
            color = WrappedOrange,
        )
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = WrappedCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Pixel heatmap (reference 1, centre card): 12 month columns × [rows], ramp by listening share. */
@Composable
private fun Heatmap(
    monthlyPlayTime: List<Long>,
    rows: Int,
    cellHeight: androidx.compose.ui.unit.Dp,
) {
    val levels =
        remember(monthlyPlayTime) {
            val max = monthlyPlayTime.maxOrNull() ?: 0L
            monthlyPlayTime.map { value ->
                if (max <= 0L || value <= 0L) 0 else (1 + value * 4 / max).toInt().coerceIn(1, 5)
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                levels.forEachIndexed { month, level ->
                    // Stair-stepped blocks: a cell lights when the month's level reaches its row,
                    // with a checker offset so columns read as irregular pixel blocks, not bars.
                    val threshold = rows - row
                    val lit = level >= threshold || (level == threshold - 1 && (month + row) % 2 == 0)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(cellHeight)
                                .background(if (lit) HeatRamp[level.coerceIn(0, HeatRamp.lastIndex)] else WrappedInkSoft),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressSegments(
    current: Int,
    count: Int,
    onDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val active = if (onDark) WrappedBlack else WrappedCream
    val inactive = if (onDark) WrappedBlack.copy(alpha = 0.28f) else WrappedCream.copy(alpha = 0.28f)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(count) { index ->
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(if (index == current) active else inactive),
            )
        }
    }
}

@Composable
private fun ArchiveTuneBrand(
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.app_icon_small),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
            fontWeight = FontWeight.Black,
            color = contentColor,
        )
    }
}

@Composable
private fun RecapBackdrop(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // Solid only: a coloured backdrop peeks through during pager overscroll /
    // swipe and bleeds the previous screen's colour onto the next.
    Box(modifier = modifier.background(WrappedBlack))
}

@Composable
private fun RecapShareButton(
    isGenerating: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = WrappedOrange,
        contentColor = WrappedCream,
        shape = MaterialTheme.shapes.large,
        icon = {
            AnimatedContent(
                targetState = isGenerating,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "shareProgress",
            ) { generating ->
                if (generating) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = WrappedCream,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = null,
                    )
                }
            }
        },
        text = {
            Text(
                text = stringResource(R.string.year_in_music_current_card),
                fontWeight = FontWeight.Black,
            )
        },
    )
}

private fun formatListeningMinutes(duration: Long): String {
    val minutes = (duration / 60_000L).coerceAtLeast(if (duration > 0L) 1L else 0L)
    return NumberFormat.getIntegerInstance().format(minutes)
}

private fun formatCount(value: Long): String = NumberFormat.getIntegerInstance().format(value)

@Composable
private fun rememberShareSafeImageRequest(data: Any?): Any? {
    val context = LocalContext.current
    return remember(data, context) {
        data?.let {
            ImageRequest
                .Builder(context)
                .allowHardware(false)
                .data(it)
                .build()
        }
    }
}

private suspend fun awaitNextPreDraw(view: View) {
    suspendCancellableCoroutine { cont ->
        val vto = view.viewTreeObserver
        val listener =
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (vto.isAlive) vto.removeOnPreDrawListener(this)
                    cont.resume(Unit)
                    return true
                }
            }
        vto.addOnPreDrawListener(listener)
        cont.invokeOnCancellation {
            if (vto.isAlive) vto.removeOnPreDrawListener(listener)
        }
        view.invalidate()
    }
}

@Immutable
private sealed interface YearInMusicRecapCard {
    val id: String
    val label: String

    data class Empty(
        val year: Int,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "empty_$year"
    }

    data class Intro(
        val year: Int,
        val totalListeningTime: Long,
        val totalSongsPlayed: Long,
        val monthlyPlayTime: List<Long>,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "intro_$year"
    }

    data class Totals(
        val totalListeningTime: Long,
        val totalSongsPlayed: Long,
        val monthlyPlayTime: List<Long>,
        val peakHour: Int?,
        val topSong: SongWithStats?,
        val topArtist: Artist?,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "totals"
    }

    data class TopSong(
        val song: SongWithStats,
        val originalSong: Song?,
        val totalListeningTime: Long,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "top_song_${song.id}"
    }

    data class RankedArtists(
        val artists: List<Artist>,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "artists_${artists.joinToString("_") { it.id }}"
    }

    data class RankedAlbums(
        val albums: List<Album>,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "albums_${albums.joinToString("_") { it.id }}"
    }

    data class Summary(
        val year: Int,
        val totalListeningTime: Long,
        val totalSongsPlayed: Long,
        val monthlyPlayTime: List<Long>,
        val peakHour: Int?,
        val topSongs: List<SongWithStats>,
        val topArtists: List<Artist>,
        val topAlbums: List<Album>,
        override val label: String,
    ) : YearInMusicRecapCard {
        override val id: String = "summary_$year"
    }
}
