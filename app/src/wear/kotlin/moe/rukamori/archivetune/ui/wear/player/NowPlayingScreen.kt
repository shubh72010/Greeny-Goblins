// Player layout adapted from Svartifoss (https://github.com/gabrielluizone/Svartifoss) — GPL-3.0.
// Their Classic face (bezel seek ring, centered text block, quadrant hint glyphs,
// full-bleed artwork) over JusPlayer's local player, in Compose. Crown = volume,
// hold-and-drag the play platter (or crown while held) scrubs, as before.
package moe.rukamori.archivetune.ui.wear.player
import moe.rukamori.archivetune.ui.wear.theme.*

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.wear.data.NowPlaying
import moe.rukamori.archivetune.ui.wear.data.Volume
import moe.rukamori.archivetune.wear.WatchAlbumArtStyle
import moe.rukamori.archivetune.wear.WatchFace
import moe.rukamori.archivetune.wear.WatchPlayerConfig
import moe.rukamori.archivetune.wear.WatchTitleSize
import moe.rukamori.archivetune.wear.WatchTypeface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/** What the player can ask of the phone. */
class PlayerActions(
    val togglePlay: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val toggleLike: () -> Unit,
    val volume: (Int) -> Unit,
    val seekTo: (Long) -> Unit,
    val openQueue: () -> Unit,
    val openMore: () -> Unit,
    val openLyrics: () -> Unit = {},
)

/**
 * Svartifoss Classic, watch-sized: artwork bleeds edge to edge under a scrim,
 * the bezel carries the progress ring, and the text block (artist over a big
 * centered title over the time line) sits in the middle. Transport is one
 * white platter between the skip glyphs; like/queue/more are the quadrant
 * hints along the bottom. The crown is volume, as on every watch media app.
 */
@Composable
fun NowPlayingScreen(
    np: NowPlaying,
    artwork: ImageBitmap?,
    volume: Volume?,
    actions: PlayerActions,
    config: WatchPlayerConfig = WatchPlayerConfig(),
) {
    val view = LocalView.current
    var rotary by remember { mutableFloatStateOf(0f) }
    // Bumped on every crown step; the readout shows while it keeps changing.
    var volumeNudge by remember { mutableIntStateOf(0) }

    // Hold-to-seek: the target while the platter is held, null otherwise.
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var scrubHeld by remember { mutableStateOf(false) }
    var scrubActivity by remember { mutableIntStateOf(0) }
    fun scrubBy(deltaMs: Long) {
        val from = scrubMs ?: return
        scrubMs = (from + deltaMs).coerceIn(0L, np.durationMs.coerceAtLeast(0L))
        scrubActivity++
    }
    fun commitScrub() {
        scrubMs?.let(actions.seekTo)
        scrubMs = null
        scrubHeld = false
    }
    val startScrub: () -> Unit = {
        scrubHeld = true
        scrubMs = np.positionAt(System.currentTimeMillis())
        scrubActivity++
    }
    val releaseScrub: () -> Unit = {
        scrubHeld = false
        scrubActivity++
    }
    // Let go and left alone for a moment: that is the answer.
    LaunchedEffect(scrubActivity, scrubHeld) {
        if (scrubMs == null || scrubHeld) return@LaunchedEffect
        delay(SCRUB_SETTLE_MS)
        commitScrub()
    }
    // A new track makes the old target meaningless.
    LaunchedEffect(np.mediaId) {
        scrubMs = null
        scrubHeld = false
    }

    val paletteAccent = remember(np.colors) {
        np.colors.getOrNull(1) ?: np.colors.firstOrNull() ?: AccentRed
    }
    val accent = remember(paletteAccent, config) { config.accentColor(paletteAccent) }
    val dimAlpha = (config.dimAlpha * when (config.face) {
        WatchFace.POSTER, WatchFace.STUDIO -> 0.55f
        WatchFace.EXPRESSIVE -> 1.15f
        else -> 1f
    }).coerceAtMost(0.85f)
    val faceFont = remember(config.typeface) {
        when (config.typeface) {
            WatchTypeface.SF_PRO -> SFPro
            WatchTypeface.POPPINS -> FontFamily(Font(R.font.poppins))
            WatchTypeface.SYSTEM -> FontFamily.Default
            WatchTypeface.SERIF -> FontFamily.Serif
            WatchTypeface.MONOSPACE -> FontFamily.Monospace
        }
    }
    val progress = rememberProgress(np)
    val fraction = progress.value
    val scrubTarget = scrubMs
    val ambient = LocalAmbient.current.active
    val buffering = np.playing && !np.advancing
    val spin = if (buffering && !ambient && scrubMs == null) {
        rememberInfiniteTransition(label = "buffering").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing)),
            label = "spin",
        )
    } else {
        null
    }
    val ringFraction = if (scrubTarget != null && np.durationMs > 0) {
        scrubTarget.toFloat() / np.durationMs
    } else {
        fraction
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { event ->
                val px = event.verticalScrollPixels
                // A notched bezel reports one big event per detent, a smooth
                // crown a stream of small ones: one step per detent either way.
                val steps = if (abs(px) >= ROTARY_STEP_PX) {
                    rotary = 0f
                    if (px > 0) 1 else -1
                } else {
                    rotary += px
                    (rotary / ROTARY_STEP_PX).toInt().also { rotary -= it * ROTARY_STEP_PX }
                }
                if (steps != 0) {
                    // While scrubbing the bezel seeks instead, five seconds a detent.
                    if (scrubMs != null) {
                        scrubBy(steps * SCRUB_STEP_MS)
                    } else {
                        actions.volume(steps)
                        volumeNudge++
                    }
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                true
            }
            // The crown goes to whichever screen is on top, so this one takes
            // focus back whenever Up Next or More is swiped away.
            .requestFocusOnHierarchyActive()
            .focusable(),
    ) {
        val w = maxWidth
        val h = maxHeight

        // Artwork mesh underneath, then the cover itself full-bleed under a
        // scrim — Classic's dimmed-artwork canvas. No cover: mesh alone.
        MeshBackground(np.colors)
        if (artwork != null && config.artStyle != WatchAlbumArtStyle.MESH) {
            val useBlur = (config.artStyle == WatchAlbumArtStyle.BLUR ||
                config.artStyle == WatchAlbumArtStyle.BLURRED_BLACK_AND_WHITE) &&
                Build.VERSION.SDK_INT >= 31
            val useBw = config.artStyle == WatchAlbumArtStyle.BLACK_AND_WHITE ||
                config.artStyle == WatchAlbumArtStyle.BLURRED_BLACK_AND_WHITE
            Image(
                bitmap = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = if (useBw) {
                    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useBlur) Modifier.graphicsLayer {
                            renderEffect = BlurEffect(16f, 16f)
                        } else Modifier,
                    ),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha)),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Transparent,
                                Color.Black.copy(alpha = (dimAlpha + 0.17f).coerceAtMost(0.8f)),
                            ),
                        ),
                    ),
            )
        }

        // The bezel seek ring: faint track, accent arc, red while scrubbing,
        // a turning segment while the stream resolves.
        if (config.showRing && config.face == WatchFace.CLASSIC) Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = 4.dp.toPx() + stroke / 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(
                color = Color.White.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke),
            )
            val turning = spin?.value
            if (turning != null) {
                drawArc(
                    color = accent,
                    startAngle = turning - 90f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            } else if (ringFraction * 360f > 0.5f) {
                drawArc(
                    color = if (scrubMs != null) AccentRed else accent,
                    startAngle = -90f,
                    sweepAngle = 360f * ringFraction.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }

        when (config.face) {
            WatchFace.MINIMAL -> MinimalFace(
                np = np, accent = accent, font = faceFont, config = config,
                fraction = ringFraction, scrubMs = scrubMs,
                onScrubStart = startScrub, onScrubBy = ::scrubBy,
                onScrubRelease = releaseScrub, onCommit = ::commitScrub,
                actions = actions, w = w, h = h,
            )
            WatchFace.EXPRESSIVE -> ExpressiveFace(
                np = np, accent = accent, font = faceFont, config = config,
                fraction = ringFraction, scrubMs = scrubMs,
                onScrubStart = startScrub, onScrubBy = ::scrubBy,
                onScrubRelease = releaseScrub, onCommit = ::commitScrub,
                actions = actions, w = w, h = h,
            )
            WatchFace.POSTER -> PosterFace(
                np = np, accent = accent, font = faceFont, config = config,
                fraction = ringFraction, scrubMs = scrubMs, studio = false,
                onScrubStart = startScrub, onScrubBy = ::scrubBy,
                onScrubRelease = releaseScrub, onCommit = ::commitScrub,
                actions = actions, w = w, h = h,
            )
            WatchFace.STUDIO -> PosterFace(
                np = np, accent = accent, font = faceFont, config = config,
                fraction = ringFraction, scrubMs = scrubMs, studio = true,
                onScrubStart = startScrub, onScrubBy = ::scrubBy,
                onScrubRelease = releaseScrub, onCommit = ::commitScrub,
                actions = actions, w = w, h = h,
            )
            WatchFace.CLASSIC -> Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Below the curved clock.
            Spacer(Modifier.height(h * 0.12f))

            if (config.showArtist && np.artist.isNotBlank()) {
                Text(
                    text = "◎ ${np.artist}",
                    style = WearType.row.copy(fontFamily = faceFont),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = w * 0.76f),
                )
                Spacer(Modifier.height(3.dp))
            }
            Text(
                text = np.title,
                style = WearType.header.copy(
                    fontSize = 24.sp * when (config.titleSize) {
                        WatchTitleSize.SMALL -> 0.85f
                        WatchTitleSize.MEDIUM -> 1f
                        WatchTitleSize.LARGE -> 1.18f
                    },
                    lineHeight = 28.sp * when (config.titleSize) {
                        WatchTitleSize.SMALL -> 0.85f
                        WatchTitleSize.MEDIUM -> 1f
                        WatchTitleSize.LARGE -> 1.18f
                    },
                    fontFamily = faceFont,
                    fontWeight = FontWeight.W800,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = w * 0.8f),
            )
            Spacer(Modifier.height(4.dp))
            if (config.showTime) Text(
                text = if (scrubTarget != null) {
                    "${formatTime(scrubTarget)} / ${formatTime(np.durationMs)}"
                } else {
                    "${formatTime((fraction * np.durationMs).toLong())} / ${formatTime(np.durationMs)}"
                },
                style = WearType.subtitle.copy(fontFamily = faceFont, fontFeatureSettings = "tnum"),
                color = Color.White,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.weight(1f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphButton(
                    icon = R.drawable.ic_previous,
                    description = stringResource(R.string.previous),
                    size = 46.dp,
                    iconSize = 26.dp,
                    enabled = np.hasPrevious,
                    background = Color.Black.copy(alpha = 0.28f),
                    onClick = actions.previous,
                )
                Spacer(Modifier.width(16.dp))
                PlayPlatter(
                    np = np,
                    scrubMs = scrubMs,
                    onToggle = actions.togglePlay,
                    onScrubStart = {
                        scrubHeld = true
                        scrubMs = np.positionAt(System.currentTimeMillis())
                        scrubActivity++
                    },
                    onScrubBy = ::scrubBy,
                    onScrubRelease = {
                        scrubHeld = false
                        scrubActivity++
                    },
                    onCommit = ::commitScrub,
                )
                Spacer(Modifier.width(16.dp))
                GlyphButton(
                    icon = R.drawable.ic_next,
                    description = stringResource(R.string.next),
                    size = 46.dp,
                    iconSize = 26.dp,
                    enabled = np.hasNext,
                    background = Color.Black.copy(alpha = 0.28f),
                    onClick = actions.next,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val chip = 40.dp
                val glyph = 20.dp
                // Only where the phone's player shows one: signed in, not a local file.
                if (np.canLike) GlyphButton(
                    icon = if (np.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                    description = stringResource(if (np.liked) R.string.loved else R.string.love),
                    size = chip,
                    iconSize = glyph,
                    tint = if (np.liked) AccentRed else Color.White.copy(alpha = 0.8f),
                    onClick = actions.toggleLike,
                )
                GlyphButton(
                    icon = R.drawable.ic_queue,
                    description = stringResource(R.string.up_next),
                    size = chip,
                    iconSize = glyph,
                    tint = Color.White.copy(alpha = 0.8f),
                    onClick = actions.openQueue,
                )
                GlyphButton(
                    icon = R.drawable.ic_more,
                    description = stringResource(R.string.more),
                    size = chip,
                    iconSize = glyph,
                    tint = Color.White.copy(alpha = 0.8f),
                    onClick = actions.openMore,
                )
            }
            Spacer(Modifier.height(h * 0.055f))
        }
        }

        VolumeReadout(volume = volume, nudge = volumeNudge, edgeInset = 5.dp)
    }
}

/**
 * The white platter: tap toggles play, hold-and-drag scrubs (the readout
 * replaces the glyph while held). Same palpability as the old disc.
 */
@Composable
private fun PlayPlatter(
    np: NowPlaying,
    scrubMs: Long?,
    width: Dp = 56.dp,
    height: Dp = 56.dp,
    shape: Shape = CircleShape,
    fill: Color = Color.White,
    glyphTint: Color = Color.Black,
    glyphSize: Dp = 26.dp,
    onToggle: () -> Unit,
    onScrubStart: () -> Unit,
    onScrubBy: (Long) -> Unit,
    onScrubRelease: () -> Unit,
    onCommit: () -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scrubbing = scrubMs != null
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        when {
            scrubbing -> 1.06f
            pressed -> 0.92f
            else -> 1f
        },
        label = "platterPress",
    )
    // Read by the gesture blocks, which live across recompositions.
    val latestScrubbing by rememberUpdatedState(scrubbing)
    val latestDuration by rememberUpdatedState(np.durationMs)
    val toggleLabel = stringResource(if (np.playing) R.string.pause else R.string.play)

    Box(
        modifier = Modifier
            .size(width, height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .semantics {
                role = Role.Button
                onClick(toggleLabel) {
                    onToggle()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    // The drag detector below owns the hold; this is set only
                    // so a hold is never also taken as a tap when let go.
                    onLongPress = {},
                    onTap = { if (latestScrubbing) onCommit() else onToggle() },
                )
            }
            .pointerInput(Unit) {
                // A full screen's width of drag covers half the song, but never
                // less than a minute, so a short track stays controllable.
                val screenPx = with(density) { 210.dp.toPx() }
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        if (latestDuration > 0) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onScrubStart()
                        }
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        if (latestScrubbing) {
                            val span = maxOf(latestDuration / 2, 60_000L)
                            onScrubBy((drag.x / screenPx * span).toLong())
                        }
                    },
                    onDragEnd = { if (latestScrubbing) onScrubRelease() },
                    onDragCancel = { if (latestScrubbing) onScrubRelease() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (scrubMs != null) {
            val from = remember(np) { np.positionAt(System.currentTimeMillis()) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatTime(scrubMs),
                    style = WearType.rowSub.copy(fontFeatureSettings = "tnum"),
                    color = glyphTint,
                )
                Text(
                    text = formatDelta(scrubMs - from),
                    style = WearType.caption.copy(fontFeatureSettings = "tnum", fontSize = 9.sp),
                    color = AccentRed,
                )
            }
        } else {
            Icon(
                painter = painterResource(if (np.playing) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = null,
                tint = glyphTint,
                modifier = Modifier.size(glyphSize),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private fun formatDelta(ms: Long): String =
    (if (ms < 0) "−" else "+") + formatTime(abs(ms))

/**
 * The playhead, run on from the last reading.
 *
 * Read in the ring's draw pass and the time line's composition, so a tick
 * redraws one arc. Twice a second is a pixel or so of ring on a
 * three-minute song, and only while the screen is on.
 */
@Composable
private fun rememberProgress(np: NowPlaying): State<Float> {
    val progress = remember { mutableFloatStateOf(np.progressAt(System.currentTimeMillis())) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The always-on screen draws its own ring once a minute; this one rests.
    val ambient = LocalAmbient.current.active
    LaunchedEffect(np, ambient) {
        progress.floatValue = np.progressAt(System.currentTimeMillis())
        if (!np.advancing || ambient) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                progress.floatValue = np.progressAt(System.currentTimeMillis())
                delay(PROGRESS_TICK_MS)
            }
        }
    }
    return progress
}


private fun titleScaleOf(config: WatchPlayerConfig): Float = when (config.titleSize) {
    WatchTitleSize.SMALL -> 0.85f
    WatchTitleSize.MEDIUM -> 1f
    WatchTitleSize.LARGE -> 1.18f
}

@Composable
private fun PillGlyph(
    icon: Int,
    description: String,
    fill: Color,
    glyphTint: Color,
    width: Dp,
    height: Dp,
    glyph: Dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(width, height)
            .clip(RoundedCornerShape(20.dp))
            .background(fill)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = if (enabled) glyphTint else glyphTint.copy(alpha = 0.35f),
            modifier = Modifier.size(glyph),
        )
    }
}

/** Minimal: mesh canvas, tick ring, top titles, three accent pills, tiny hints. */
@Composable
private fun MinimalFace(
    np: NowPlaying,
    accent: Color,
    font: FontFamily,
    config: WatchPlayerConfig,
    fraction: Float,
    scrubMs: Long?,
    onScrubStart: () -> Unit,
    onScrubBy: (Long) -> Unit,
    onScrubRelease: () -> Unit,
    onCommit: () -> Unit,
    actions: PlayerActions,
    w: Dp,
    h: Dp,
) {
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White
    val scale = titleScaleOf(config)
    Box(Modifier.fillMaxSize()) {
        if (config.showRing) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = minOf(size.width, size.height) / 2f - 7.dp.toPx()
                val ticks = 60
                for (i in 0 until ticks) {
                    val frac = i / (ticks - 1).toFloat()
                    val filled = frac <= fraction.coerceIn(0f, 1f)
                    val ang = Math.toRadians((frac * 360f - 90f).toDouble())
                    val r1 = radius - 4.dp.toPx()
                    val r2 = radius + if (filled) 1.5.dp.toPx() else 0f
                    drawLine(
                        color = if (filled) accent else Color.White.copy(alpha = 0.20f),
                        start = Offset(cx + cos(ang).toFloat() * r1, cy + sin(ang).toFloat() * r1),
                        end = Offset(cx + cos(ang).toFloat() * r2, cy + sin(ang).toFloat() * r2),
                        strokeWidth = if (filled) 2.5.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(h * 0.11f))
            Text(
                text = np.title,
                style = WearType.header.copy(fontFamily = font, fontSize = 17.sp * scale, fontWeight = FontWeight.W700),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = w * 0.72f),
            )
            if (config.showArtist && np.artist.isNotBlank()) {
                Text(
                    text = np.artist,
                    style = WearType.caption.copy(fontFamily = font),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = w * 0.7f),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillGlyph(
                    icon = R.drawable.ic_previous, description = stringResource(R.string.previous),
                    fill = accent, glyphTint = onAccent, width = 46.dp, height = 58.dp, glyph = 22.dp,
                    enabled = np.hasPrevious, onClick = actions.previous,
                )
                Spacer(Modifier.width(12.dp))
                PlayPlatter(
                    np = np, scrubMs = scrubMs, width = 56.dp, height = 66.dp,
                    shape = RoundedCornerShape(20.dp), fill = accent, glyphTint = onAccent, glyphSize = 26.dp,
                    onToggle = actions.togglePlay, onScrubStart = onScrubStart,
                    onScrubBy = onScrubBy, onScrubRelease = onScrubRelease, onCommit = onCommit,
                )
                Spacer(Modifier.width(12.dp))
                PillGlyph(
                    icon = R.drawable.ic_next, description = stringResource(R.string.next),
                    fill = accent, glyphTint = onAccent, width = 46.dp, height = 58.dp, glyph = 22.dp,
                    enabled = np.hasNext, onClick = actions.next,
                )
            }
            Spacer(Modifier.height(6.dp))
            if (config.showTime) {
                Text(
                    text = if (scrubMs != null) {
                        "${formatTime(scrubMs)} / ${formatTime(np.durationMs)}"
                    } else {
                        "${formatTime((fraction * np.durationMs).toLong())} / ${formatTime(np.durationMs)}"
                    },
                    style = WearType.caption.copy(fontFamily = font, fontFeatureSettings = "tnum"),
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (np.canLike) GlyphButton(
                    icon = if (np.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                    description = stringResource(if (np.liked) R.string.loved else R.string.love),
                    size = 34.dp, iconSize = 17.dp,
                    tint = if (np.liked) AccentRed else Color.White.copy(alpha = 0.65f),
                    onClick = actions.toggleLike,
                )
                GlyphButton(
                    icon = R.drawable.ic_queue, description = stringResource(R.string.up_next),
                    size = 34.dp, iconSize = 17.dp, tint = Color.White.copy(alpha = 0.65f),
                    onClick = actions.openQueue,
                )
                GlyphButton(
                    icon = R.drawable.ic_more, description = stringResource(R.string.more),
                    size = 34.dp, iconSize = 17.dp, tint = Color.White.copy(alpha = 0.65f),
                    onClick = actions.openMore,
                )
            }
            Spacer(Modifier.height(h * 0.06f))
        }
    }
}

/** Expressive: heavy dim, top titles, three big accent pills, disc hints below. */
@Composable
private fun ExpressiveFace(
    np: NowPlaying,
    accent: Color,
    font: FontFamily,
    config: WatchPlayerConfig,
    fraction: Float,
    scrubMs: Long?,
    onScrubStart: () -> Unit,
    onScrubBy: (Long) -> Unit,
    onScrubRelease: () -> Unit,
    onCommit: () -> Unit,
    actions: PlayerActions,
    w: Dp,
    h: Dp,
) {
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White
    val scale = titleScaleOf(config)
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(h * 0.09f))
        Text(
            text = np.title,
            style = WearType.header.copy(fontFamily = font, fontSize = 20.sp * scale, fontWeight = FontWeight.W700),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = w * 0.78f),
        )
        if (config.showArtist && np.artist.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "◎ ${np.artist}",
                style = WearType.rowSub.copy(fontFamily = font, fontWeight = FontWeight.W600),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = w * 0.76f),
            )
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillGlyph(
                icon = R.drawable.ic_previous, description = stringResource(R.string.previous),
                fill = accent, glyphTint = onAccent, width = 52.dp, height = 66.dp, glyph = 24.dp,
                enabled = np.hasPrevious, onClick = actions.previous,
            )
            Spacer(Modifier.width(12.dp))
            PlayPlatter(
                np = np, scrubMs = scrubMs, width = 62.dp, height = 76.dp,
                shape = RoundedCornerShape(22.dp), fill = accent, glyphTint = onAccent, glyphSize = 28.dp,
                onToggle = actions.togglePlay, onScrubStart = onScrubStart,
                onScrubBy = onScrubBy, onScrubRelease = onScrubRelease, onCommit = onCommit,
            )
            Spacer(Modifier.width(12.dp))
            PillGlyph(
                icon = R.drawable.ic_next, description = stringResource(R.string.next),
                fill = accent, glyphTint = onAccent, width = 52.dp, height = 66.dp, glyph = 24.dp,
                enabled = np.hasNext, onClick = actions.next,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (config.showTime) {
            Text(
                text = if (scrubMs != null) {
                    formatTime(scrubMs)
                } else {
                    formatTime((fraction * np.durationMs).toLong())
                },
                style = WearType.caption.copy(fontFamily = font, fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (np.canLike) GlyphButton(
                icon = if (np.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                description = stringResource(if (np.liked) R.string.loved else R.string.love),
                size = 44.dp, iconSize = 20.dp,
                tint = if (np.liked) AccentRed else Color.White,
                background = Color.Black.copy(alpha = 0.35f),
                onClick = actions.toggleLike,
            )
            GlyphButton(
                icon = R.drawable.ic_queue, description = stringResource(R.string.up_next),
                size = 44.dp, iconSize = 20.dp, tint = Color.White,
                background = Color.Black.copy(alpha = 0.35f),
                onClick = actions.openQueue,
            )
            GlyphButton(
                icon = R.drawable.ic_more, description = stringResource(R.string.more),
                size = 44.dp, iconSize = 20.dp, tint = Color.White,
                background = Color.Black.copy(alpha = 0.35f),
                onClick = actions.openMore,
            )
        }
        Spacer(Modifier.height(h * 0.06f))
    }
}

/** Poster (thin progress bar) and Studio (bar-less, brighter): centered text block. */
@Composable
private fun PosterFace(
    np: NowPlaying,
    accent: Color,
    font: FontFamily,
    config: WatchPlayerConfig,
    fraction: Float,
    scrubMs: Long?,
    studio: Boolean,
    onScrubStart: () -> Unit,
    onScrubBy: (Long) -> Unit,
    onScrubRelease: () -> Unit,
    onCommit: () -> Unit,
    actions: PlayerActions,
    w: Dp,
    h: Dp,
) {
    val scale = titleScaleOf(config)
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text(
            text = if (studio) np.title else np.title.lowercase(),
            style = WearType.header.copy(fontFamily = font, fontSize = 21.sp * scale, fontWeight = FontWeight.W700),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = w * 0.8f),
        )
        if (config.showArtist && np.artist.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = "◎ ${np.artist.uppercase()}",
                style = WearType.caption.copy(fontFamily = font, letterSpacing = 1.5.sp),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = w * 0.76f),
            )
        }
        if (!studio) {
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .width(w * 0.55f)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent),
                )
            }
        }
        if (config.showTime) {
            Spacer(Modifier.height(5.dp))
            Text(
                text = if (scrubMs != null) {
                    "${formatTime(scrubMs)} / ${formatTime(np.durationMs)}"
                } else {
                    "${formatTime((fraction * np.durationMs).toLong())} / ${formatTime(np.durationMs)}"
                },
                style = WearType.caption.copy(fontFamily = font, fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(
                icon = R.drawable.ic_previous, description = stringResource(R.string.previous),
                size = 42.dp, iconSize = 22.dp, enabled = np.hasPrevious,
                tint = Color.White.copy(alpha = 0.85f),
                background = Color.Black.copy(alpha = 0.25f),
                onClick = actions.previous,
            )
            Spacer(Modifier.width(14.dp))
            PlayPlatter(
                np = np, scrubMs = scrubMs, width = 48.dp, height = 48.dp, glyphSize = 22.dp,
                onToggle = actions.togglePlay, onScrubStart = onScrubStart,
                onScrubBy = onScrubBy, onScrubRelease = onScrubRelease, onCommit = onCommit,
            )
            Spacer(Modifier.width(14.dp))
            GlyphButton(
                icon = R.drawable.ic_next, description = stringResource(R.string.next),
                size = 42.dp, iconSize = 22.dp, enabled = np.hasNext,
                tint = Color.White.copy(alpha = 0.85f),
                background = Color.Black.copy(alpha = 0.25f),
                onClick = actions.next,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (np.canLike) GlyphButton(
                icon = if (np.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                description = stringResource(if (np.liked) R.string.loved else R.string.love),
                size = 40.dp, iconSize = 20.dp,
                tint = if (np.liked) AccentRed else Color.White.copy(alpha = 0.85f),
                background = Color.Black.copy(alpha = 0.25f),
                onClick = actions.toggleLike,
            )
            GlyphButton(
                icon = R.drawable.ic_queue, description = stringResource(R.string.up_next),
                size = 40.dp, iconSize = 20.dp, tint = Color.White.copy(alpha = 0.85f),
                background = Color.Black.copy(alpha = 0.25f),
                onClick = actions.openQueue,
            )
            GlyphButton(
                icon = R.drawable.ic_more, description = stringResource(R.string.more),
                size = 40.dp, iconSize = 20.dp, tint = Color.White.copy(alpha = 0.85f),
                background = Color.Black.copy(alpha = 0.25f),
                onClick = actions.openMore,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/** A round glyph button that dips when pressed instead of rippling. */
@Composable
fun GlyphButton(
    @DrawableRes icon: Int,
    description: String,
    size: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.White,
    background: Color = Color.Transparent,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, label = "glyphPress")
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(if (pressed) background.copy(alpha = (background.alpha + 0.12f).coerceAtMost(1f)) else background)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * The phone's volume as an arc on the right edge, where the crown is — shown
 * while the crown turns and gone a moment after.
 */
@Composable
private fun BoxScope.VolumeReadout(volume: Volume?, nudge: Int, edgeInset: Dp) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(nudge) {
        if (nudge == 0) return@LaunchedEffect
        visible = true
        delay(VOLUME_SHOWN_MS)
        visible = false
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 120 else 400), label = "volumeAlpha")
    val fraction by animateFloatAsState(volume?.fraction ?: 0f, tween(120), label = "volumeLevel")
    if (alpha == 0f || volume == null) return

    Canvas(
        Modifier
            .matchParentSize()
            .graphicsLayer { this.alpha = alpha },
    ) {
        val stroke = 6.dp.toPx()
        val inset = edgeInset.toPx() + stroke / 2f
        val topLeft = Offset(inset, inset)
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        // 0° is three o'clock; the arc is centred on it and fills upwards.
        drawArc(
            color = Color.White.copy(alpha = 0.25f),
            startAngle = VOLUME_ARC / 2f,
            sweepAngle = -VOLUME_ARC,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        if (fraction > 0f) {
            drawArc(
                color = Color.White,
                startAngle = VOLUME_ARC / 2f,
                sweepAngle = -VOLUME_ARC * fraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
    Row(
        Modifier
            .align(Alignment.CenterEnd)
            .padding(end = edgeInset + 16.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_volume),
            contentDescription = stringResource(R.string.volume),
            tint = Color.White,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = (fraction * 100).roundToInt().toString(),
            style = WearType.caption,
            color = Color.White,
        )
    }
}

/** Crown travel per volume step, for crowns that report a stream of small events. */
private const val ROTARY_STEP_PX = 48f
private const val PROGRESS_TICK_MS = 500L
private const val VOLUME_SHOWN_MS = 1_400L
private const val VOLUME_ARC = 64f
private const val SCRUB_STEP_MS = 5_000L
private const val SCRUB_SETTLE_MS = 1_200L
