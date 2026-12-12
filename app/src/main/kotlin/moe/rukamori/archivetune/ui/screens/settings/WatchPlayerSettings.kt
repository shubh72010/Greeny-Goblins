/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.WatchPlayerConfigKey
import moe.rukamori.archivetune.ui.component.EnumListPreference
import moe.rukamori.archivetune.ui.component.LocalSettingsHighlight
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.utils.rememberPreference
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import moe.rukamori.archivetune.wear.NowPlayingInfo
import moe.rukamori.archivetune.wear.WatchAlbumArtStyle
import moe.rukamori.archivetune.wear.WatchAlwaysOn
import moe.rukamori.archivetune.wear.WatchColorTreatment
import moe.rukamori.archivetune.wear.WatchDimLevel
import moe.rukamori.archivetune.wear.WatchFace
import moe.rukamori.archivetune.wear.WatchPlayerConfig
import moe.rukamori.archivetune.wear.WatchPlayerConfigSender
import moe.rukamori.archivetune.wear.WatchTitleSize
import moe.rukamori.archivetune.wear.WatchTypeface

private val PICKED_SWATCHES = listOf(
    "#FA2D48", "#FFFFFF", "#0A84FF", "#30D158",
    "#FF9F0A", "#FFD60A", "#BF5AF2", "#64D2FF",
)

private fun WatchFace.label(): String = when (this) {
    WatchFace.MINIMAL -> "Minimal"
    WatchFace.CLASSIC -> "Classic"
    WatchFace.EXPRESSIVE -> "Expressive"
    WatchFace.POSTER -> "Poster"
    WatchFace.STUDIO -> "Studio"
}

private fun WatchColorTreatment.label(): String = when (this) {
    WatchColorTreatment.FOLLOW -> "Follow face"
    WatchColorTreatment.NORMAL -> "Picked colour"
    WatchColorTreatment.DESATURATED -> "Soft album color"
    WatchColorTreatment.EXPRESSIVE -> "Album palette"
    WatchColorTreatment.COMPLEMENTARY -> "Complementary"
    WatchColorTreatment.TRIADIC -> "Triadic"
    WatchColorTreatment.ANALOGOUS -> "Analogous"
    WatchColorTreatment.MONOCHROME -> "Monochrome"
    WatchColorTreatment.DUOTONE -> "Duotone"
    WatchColorTreatment.MATERIAL_YOU -> "Material You"
    WatchColorTreatment.VIVID -> "Vivid"
    WatchColorTreatment.TRUE_COLOR -> "True color"
    WatchColorTreatment.SUBTLE -> "Subtle"
}

private fun typefaceFont(typeface: WatchTypeface): FontFamily = when (typeface) {
    WatchTypeface.SF_PRO -> FontFamily(
        Font(R.font.sf_pro_display_regular),
        Font(R.font.sf_pro_display_medium, FontWeight.Medium),
        Font(R.font.sf_pro_display_semibold, FontWeight.SemiBold),
        Font(R.font.sf_pro_display_bold, FontWeight.Bold),
    )
    WatchTypeface.POPPINS -> FontFamily(Font(R.font.poppins))
    WatchTypeface.SYSTEM -> FontFamily.Default
    WatchTypeface.SERIF -> FontFamily.Serif
    WatchTypeface.MONOSPACE -> FontFamily.Monospace
}

/**
 * Svartifoss appearance editor, JusPlayer edition: live watch-face preview,
 * theme carousel, quick adjustments. Every change persists locally and is
 * pushed to the paired watch over the Data Layer.
 */
@Composable
fun WatchPlayerSettings(navController: NavController, highlight: String? = null) {
    val context = LocalContext.current
    val (json, onJsonChange) = rememberPreference(
        WatchPlayerConfigKey,
        defaultValue = WatchPlayerConfig().toJson(),
    )
    val config = remember(json) { WatchPlayerConfig.decode(json) }
    val sendStatus by WatchPlayerConfigSender.status.collectAsStateWithLifecycle()
    val connectedDevices by WatchPlayerConfigSender.connectedDevices.collectAsStateWithLifecycle()
    val nowPlaying by WatchPlayerConfigSender.nowPlaying.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        WatchPlayerConfigSender.refreshDevices(context)
        WatchPlayerConfigSender.refreshNowPlaying(context)
    }
    LaunchedEffect(sendStatus) {
        if (sendStatus.startsWith("Sent")) WatchPlayerConfigSender.refreshDevices(context)
    }

    fun update(next: WatchPlayerConfig) {
        onJsonChange(next.toJson())
        WatchPlayerConfigSender.publish(context, next)
    }

    Scaffold { innerPadding ->
        val topPadding = innerPadding.calculateTopPadding()
        Column(
            Modifier
                .padding(top = topPadding)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(bottom = SettingsDimensions.ScreenBottomPadding),
        ) {
            CompositionLocalProvider(LocalSettingsHighlight provides highlight) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                ) {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Watch appearance",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    WatchFacePreview(config = config, previewSize = 232.dp, nowPlaying = nowPlaying)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = config.face.label(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = connectedDevices.firstOrNull()?.let { device ->
                        if (device.nearby) "${device.name} • nearby" else device.name
                    } ?: "No watch connected",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))

                Text(
                    text = "WATCH THEMES",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    items(WatchFace.entries, key = { it.name }) { face ->
                        val selected = face == config.face
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                Box(
                                    Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (selected) 2.5.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .clickable { update(config.copy(face = face)) },
                                ) {
                                    WatchFacePreview(config = config.copy(face = face), previewSize = 68.dp)
                                }
                                if (selected) {
                                    Box(
                                        Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(face.label(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))

                Text(
                    text = "QUICK ADJUSTMENTS",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                Text(
                    text = "Changes are saved to ${config.face.label()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                PreferenceGroup {
                    item {
                        EnumListPreference(
                            icon = null,
                            title = { Text("Watch color treatment") },
                            highlightKey = "watch_treatment",
                            selectedValue = config.treatment,
                            onValueSelected = { update(config.copy(treatment = it)) },
                            valueText = { it.label() },
                        )
                    }
                    if (config.treatment == WatchColorTreatment.NORMAL) {
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                items(PICKED_SWATCHES, key = { it }) { hex ->
                                    val selected = hex.equals(config.pickedColorHex, ignoreCase = true)
                                    Box(
                                        Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(android.graphics.Color.parseColor(hex)))
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape,
                                            )
                                            .clickable { update(config.copy(pickedColorHex = hex)) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        EnumListPreference(
                            icon = null,
                            title = { Text("Typeface") },
                            highlightKey = "watch_font",
                            selectedValue = config.typeface,
                            onValueSelected = { update(config.copy(typeface = it)) },
                            valueText = {
                                when (it) {
                                    WatchTypeface.SF_PRO -> "SF Pro"
                                    WatchTypeface.POPPINS -> "Poppins"
                                    WatchTypeface.SYSTEM -> "System"
                                    WatchTypeface.SERIF -> "Serif"
                                    WatchTypeface.MONOSPACE -> "Monospace"
                                }
                            },
                        )
                    }
                    item {
                        EnumListPreference(
                            icon = null,
                            title = { Text("Album art style") },
                            highlightKey = "watch_art_style",
                            selectedValue = config.artStyle,
                            onValueSelected = { update(config.copy(artStyle = it)) },
                            valueText = {
                                when (it) {
                                    WatchAlbumArtStyle.COVER -> "Cover"
                                    WatchAlbumArtStyle.BLUR -> "Blur"
                                    WatchAlbumArtStyle.BLACK_AND_WHITE -> "Black & white"
                                    WatchAlbumArtStyle.BLURRED_BLACK_AND_WHITE -> "Blurred B&W"
                                    WatchAlbumArtStyle.MESH -> "Mesh"
                                }
                            },
                        )
                    }
                    item {
                        EnumListPreference(
                            icon = null,
                            title = { Text("Always-on style") },
                            highlightKey = "watch_aod",
                            selectedValue = config.alwaysOn,
                            onValueSelected = { update(config.copy(alwaysOn = it)) },
                            valueText = {
                                when (it) {
                                    WatchAlwaysOn.FOLLOW -> "Follow face"
                                    WatchAlwaysOn.MINIMAL -> "Minimal"
                                    WatchAlwaysOn.OFF -> "Off"
                                }
                            },
                        )
                    }
                }

                Text(
                    text = "ON SCREEN",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                PreferenceGroup {
                    item {
                        SwitchPreference(
                            title = { Text("Progress ring") },
                            highlightKey = "watch_ring",
                            checked = config.showRing,
                            onCheckedChange = { update(config.copy(showRing = it)) },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = { Text("Time line") },
                            highlightKey = "watch_time",
                            checked = config.showTime,
                            onCheckedChange = { update(config.copy(showTime = it)) },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = { Text("Artist line") },
                            highlightKey = "watch_artist",
                            checked = config.showArtist,
                            onCheckedChange = { update(config.copy(showArtist = it)) },
                        )
                    }
                    item {
                        EnumListPreference(
                            icon = null,
                            title = { Text("Title size") },
                            highlightKey = "watch_title_size",
                            selectedValue = config.titleSize,
                            onValueSelected = { update(config.copy(titleSize = it)) },
                            valueText = {
                                when (it) {
                                    WatchTitleSize.SMALL -> "Small"
                                    WatchTitleSize.MEDIUM -> "Medium"
                                    WatchTitleSize.LARGE -> "Large"
                                }
                            },
                        )
                    }
                    item {
                        EnumListPreference(
                            icon = null,
                            title = { Text("Artwork dim") },
                            highlightKey = "watch_dim",
                            selectedValue = config.dim,
                            onValueSelected = { update(config.copy(dim = it)) },
                            valueText = {
                                when (it) {
                                    WatchDimLevel.LIGHT -> "Light"
                                    WatchDimLevel.MEDIUM -> "Medium"
                                    WatchDimLevel.HEAVY -> "Heavy"
                                }
                            },
                        )
                    }
                }

                if (sendStatus.isNotBlank()) {
                    Text(
                        text = sendStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

private val SAMPLE_BLOBS = listOf(
    Color(0xFFB8543F), Color(0xFF7A4A8C), Color(0xFF3E6B8C), Color(0xFF8C5A2E),
)
private val SAMPLE_BLOBS_BW = listOf(
    Color(0xFF8A8A8A), Color(0xFF6E6E6E), Color(0xFF9A9A9A), Color(0xFF7A7A7A),
)

/**
 * Schematic live preview of the selected face with sample metadata.
 * Colours run through the same treatment resolver the watch uses.
 */
@Composable
private fun WatchFacePreview(
    config: WatchPlayerConfig,
    previewSize: Dp,
    nowPlaying: NowPlayingInfo? = null,
) {
    val accent = config.accentColor(SAMPLE_BLOBS[1])
    val font = typefaceFont(config.typeface)
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White
    val bw = config.artStyle == WatchAlbumArtStyle.BLACK_AND_WHITE ||
        config.artStyle == WatchAlbumArtStyle.BLURRED_BLACK_AND_WHITE
    val blobs = if (bw) SAMPLE_BLOBS_BW else SAMPLE_BLOBS
    val fraction = if (nowPlaying != null && nowPlaying.durationMs > 0) {
        (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f)
    } else {
        0.37f
    }
    val artworkUrl = nowPlaying?.artworkUrl?.takeIf { it.isNotBlank() }
    val showArtwork = artworkUrl != null && config.artStyle != WatchAlbumArtStyle.MESH
    val timeText = if (nowPlaying != null && nowPlaying.durationMs > 0) {
        "${formatPreviewClock(nowPlaying.positionMs)} / ${formatPreviewClock(nowPlaying.durationMs)}"
    } else {
        "1:07 / 3:12"
    }
    val playIcon = if (nowPlaying?.isPlaying == true) Icons.Filled.Pause else Icons.Filled.PlayArrow

    BoxWithConstraints(Modifier.size(previewSize).clip(CircleShape)) {
        val s = maxWidth / 232.dp
        if (showArtwork) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            if (!showArtwork) drawRect(Color(0xFF17171E))
            val anchors = listOf(0.30f to 0.32f, 0.74f to 0.28f, 0.62f to 0.78f, 0.24f to 0.74f)
            if (!showArtwork) blobs.forEachIndexed { index, color ->
                val (fx, fy) = anchors[index]
                val center = Offset(size.width * fx, size.height * fy)
                val radius = size.minDimension * 0.42f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0f)),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
            when (config.face) {
                WatchFace.CLASSIC -> if (config.showRing) {
                    val stroke = (3f * s).dp.toPx()
                    val inset = (4f * s).dp.toPx() + stroke / 2f
                    drawArc(
                        color = Color.White.copy(alpha = 0.18f), startAngle = 0f, sweepAngle = 360f,
                        useCenter = false, topLeft = Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                        style = Stroke(stroke),
                    )
                    drawArc(
                        color = accent, startAngle = -90f, sweepAngle = 360f * fraction,
                        useCenter = false, topLeft = Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                WatchFace.MINIMAL -> if (config.showRing) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = size.minDimension / 2f - (7f * s).dp.toPx()
                    for (i in 0 until 60) {
                        val frac = i / 59f
                        val filled = frac <= fraction
                        val ang = Math.toRadians((frac * 360f - 90f).toDouble())
                        val r1 = radius - (4f * s).dp.toPx()
                        val r2 = radius + if (filled) (1.5f * s).dp.toPx() else 0f
                        drawLine(
                            color = if (filled) accent else Color.White.copy(alpha = 0.20f),
                            start = Offset(cx + kotlin.math.cos(ang).toFloat() * r1, cy + kotlin.math.sin(ang).toFloat() * r1),
                            end = Offset(cx + kotlin.math.cos(ang).toFloat() * r2, cy + kotlin.math.sin(ang).toFloat() * r2),
                            strokeWidth = if (filled) (2.5f * s).dp.toPx() else (1.5f * s).dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                else -> Unit
            }
        }
        val dim = config.dimAlpha * when (config.face) {
            WatchFace.POSTER, WatchFace.STUDIO -> 0.55f
            WatchFace.EXPRESSIVE -> 1.15f
            else -> 1f
        }
        if (config.face != WatchFace.MINIMAL && config.artStyle != WatchAlbumArtStyle.MESH) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.coerceAtMost(0.85f) * 0.8f)))
        }

        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val realTitle = nowPlaying?.title?.takeIf { it.isNotBlank() }
            val titleText = when {
                realTitle != null && config.face == WatchFace.POSTER -> realTitle.lowercase()
                realTitle != null -> realTitle
                config.face == WatchFace.POSTER -> "song title"
                else -> "Song title"
            }
            val artistText = nowPlaying?.artist?.takeIf { it.isNotBlank() } ?: "Artist name"
            when (config.face) {
                WatchFace.MINIMAL, WatchFace.EXPRESSIVE -> {
                    Spacer(Modifier.height(previewSize * 0.10f))
                    Text(titleText, style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = (if (config.face == WatchFace.MINIMAL) 15f else 17f).sp * s), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = previewSize * 0.14f))
                    if (config.showArtist) {
                        Text("◎ $artistText", style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontSize = 10f.sp * s), color = accent, maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PreviewPill(accent, onAccent, s, Icons.Filled.SkipPrevious)
                        Spacer(Modifier.width((10f * s).dp))
                        PreviewPlayPill(accent, onAccent, s, nowPlaying?.isPlaying == true)
                        Spacer(Modifier.width((10f * s).dp))
                        PreviewPill(accent, onAccent, s, Icons.Filled.SkipNext)
                    }
                    if (config.showTime) {
                        Spacer(Modifier.height((4f * s).dp))
                        Text(timeText, style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontSize = 10f.sp * s), color = Color.White.copy(alpha = 0.85f))
                    }
                    Spacer(Modifier.weight(1f))
                }
                WatchFace.CLASSIC -> {
                    Spacer(Modifier.height(previewSize * 0.17f))
                    if (config.showArtist) {
                        Text("◎ $artistText", style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 12f.sp * s), color = accent, maxLines = 1, modifier = Modifier.padding(horizontal = previewSize * 0.16f))
                    }
                    Text(titleText, style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontWeight = FontWeight.ExtraBold, fontSize = 21f.sp * s), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = previewSize * 0.13f))
                    if (config.showTime) {
                        Text(timeText, style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontSize = 11f.sp * s), color = Color.White, maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size((26f * s).dp))
                        Spacer(Modifier.width((14f * s).dp))
                        Box(Modifier.size((52f * s).dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                            Icon(playIcon, contentDescription = null, tint = Color.Black, modifier = Modifier.size((24f * s).dp))
                        }
                        Spacer(Modifier.width((14f * s).dp))
                        Icon(Icons.Filled.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size((26f * s).dp))
                    }
                    Spacer(Modifier.height(previewSize * 0.16f))
                }
                WatchFace.POSTER, WatchFace.STUDIO -> {
                    Spacer(Modifier.weight(1f))
                    Text(titleText, style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 19f.sp * s), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = previewSize * 0.14f))
                    if (config.showArtist) {
                        Text("◎ ${artistText.uppercase()}", style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontSize = 9f.sp * s, letterSpacing = 1.2.sp), color = accent, maxLines = 1)
                    }
                    if (config.face == WatchFace.POSTER) {
                        Spacer(Modifier.height((8f * s).dp))
                        Box(Modifier.width(previewSize * 0.5f).height((2.5f * s).dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                            Box(Modifier.fillMaxWidth(fraction).height((2.5f * s).dp).clip(CircleShape).background(accent))
                        }
                    }
                    if (config.showTime) {
                        Spacer(Modifier.height((4f * s).dp))
                        Text(timeText, style = androidx.compose.ui.text.TextStyle(fontFamily = font, fontSize = 10f.sp * s), color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                    }
                    Spacer(Modifier.height((10f * s).dp))
                    Box(Modifier.size((44f * s).dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(playIcon, contentDescription = null, tint = Color.Black, modifier = Modifier.size((20f * s).dp))
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PreviewPill(fill: Color, tint: Color, scale: Float, imageVector: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier.size(width = (46f * scale).dp, height = (58f * scale).dp).clip(androidx.compose.foundation.shape.RoundedCornerShape((18f * scale).dp)).background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector, contentDescription = null, tint = tint, modifier = Modifier.size((22f * scale).dp))
    }
}

@Composable
private fun PreviewPlayPill(fill: Color, tint: Color, scale: Float, isPlaying: Boolean = true) {
    Box(
        Modifier.size(width = (56f * scale).dp, height = (68f * scale).dp).clip(androidx.compose.foundation.shape.RoundedCornerShape((20f * scale).dp)).background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, tint = tint, modifier = Modifier.size((26f * scale).dp))
    }
}

private fun formatPreviewClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
