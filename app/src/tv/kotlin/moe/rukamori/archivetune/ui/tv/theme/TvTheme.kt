package moe.rukamori.archivetune.ui.tv.theme

import androidx.compose.material3.MaterialTheme as MobileMaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily

object TvDimensions {
    val SafeMarginHorizontal = 42.dp
    val SafeMarginVertical = 24.dp
    val TopBarHeight = 64.dp
    val ContentTop = TopBarHeight + 18.dp
    val CardSmall = 128.dp
    val CardMedium = 160.dp
    val CardLarge = 200.dp
    val ShelfSpacing = 32.dp
    val CardSpacing = 22.dp
    val ListItemSpacing = 12.dp
}

@Immutable
data class TvColorPalette(
    val background: Color,
    val backgroundElevated: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceFocused: Color,
    val surfaceSelected: Color,
    val accentRed: Color,
    val accentPink: Color,
    val accentCoral: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val borderSubtle: Color,
    val borderFocused: Color,
    val borderFocusedWhite: Color,
    val scrimDark: Color,
    val glassOverlay: Color,
    val glassOverlayFocused: Color,
    val backgroundGradient: Brush,
)

private val TvDarkPalette = TvColorPalette(
    background = Color(0xFF000000),
    backgroundElevated = Color(0xFF141416),
    surface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFF28282B),
    surfaceFocused = Color(0xFF333336),
    surfaceSelected = Color(0xFF3A3A3D),
    accentRed = Color(0xFFFA2D48),
    accentPink = Color(0xFFFF375F),
    accentCoral = Color(0xFFFC3C44),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xB8FFFFFF),
    textMuted = Color(0x80FFFFFF),
    borderSubtle = Color(0x18FFFFFF),
    borderFocused = Color(0xCCFFFFFF),
    borderFocusedWhite = Color(0xFFFFFFFF),
    scrimDark = Color(0xD9000000),
    glassOverlay = Color(0x28FFFFFF),
    glassOverlayFocused = Color(0x40FFFFFF),
    backgroundGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF18181A), Color(0xFF0E0E10), Color(0xFF000000)),
    ),
)

private val TvOledPalette = TvDarkPalette.copy(
    background = Color(0xFF000000),
    backgroundElevated = Color(0xFF000000),
    surface = Color(0xFF050505),
    surfaceVariant = Color(0xFF101012),
    surfaceFocused = Color(0xFF1A1A1D),
    borderSubtle = Color(0x12FFFFFF),
    glassOverlay = Color(0x18FFFFFF),
    backgroundGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF000000), Color(0xFF000000)),
    ),
)

val LocalTvColors = staticCompositionLocalOf { TvDarkPalette }

object TvColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.background
    val BackgroundElevated: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.backgroundElevated
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.surface
    val SurfaceVariant: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.surfaceVariant
    val SurfaceFocused: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.surfaceFocused
    val SurfaceSelected: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.surfaceSelected
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.textMuted
    val BorderSubtle: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.borderSubtle
    val BorderFocused: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.borderFocused
    val BorderFocusedWhite: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.borderFocusedWhite
    val ScrimDark: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.scrimDark
    val GlassOverlay: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassOverlay
    val GlassOverlayFocused: Color @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassOverlayFocused
    val BackgroundGradient: Brush @Composable @ReadOnlyComposable get() = LocalTvColors.current.backgroundGradient
}

object TvThemeColors {
    val current: TvColorPalette @Composable @ReadOnlyComposable get() = LocalTvColors.current
}

object TvGlass {
    val Canvas = Color(0xFF0E0E10)
    val Fill = Color.White.copy(alpha = 0.10f)
    val FillStrong = Color.White.copy(alpha = 0.18f)
    val FillSelected = Color.White.copy(alpha = 0.28f)
    val Bar = Color.White.copy(alpha = 0.08f)
    val Placeholder = Color(0xFF2E2F33)
    val Hairline = Color.White.copy(alpha = 0.10f)

    val Platter = Color.White
    val OnPlatter = Color(0xFF0C0C0E)
    val OnPlatterSecondary = Color(0xFF0C0C0E).copy(alpha = 0.60f)

    val TextPrimary = Color.White
    val TextSecondary = Color.White.copy(alpha = 0.60f)
    val TextTertiary = Color.White.copy(alpha = 0.38f)

    val Accent: Color
        @Composable
        @ReadOnlyComposable
        get() = MobileMaterialTheme.colorScheme.primary

    val AppleRed = Color(0xFFFA2D48)
    val Destructive = Color(0xFFFF453A)
}

object TvType {
    val LargeTitle = TextStyle(fontWeight = FontWeight.W700, fontSize = 29.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp)
    val Title = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp)
    val Headline = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, lineHeight = 20.sp)
    val Body = TextStyle(fontWeight = FontWeight.W500, fontSize = 14.sp, lineHeight = 18.sp)
    val Callout = TextStyle(fontWeight = FontWeight.W400, fontSize = 13.sp, lineHeight = 18.sp)
    val CardTitle = TextStyle(fontWeight = FontWeight.W500, fontSize = 12.sp, lineHeight = 15.sp)
    val Caption = TextStyle(fontWeight = FontWeight.W400, fontSize = 11.sp, lineHeight = 14.sp)
    val Tab = TextStyle(fontWeight = FontWeight.W600, fontSize = 13.sp, lineHeight = 17.sp)
}

val LocalTvFontFamily = compositionLocalOf<FontFamily> { FontFamily.Default }

fun createTvTypography(palette: TvColorPalette, fontFamily: FontFamily): Typography = Typography(
    displayLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W800, fontSize = 37.sp, lineHeight = 44.sp, letterSpacing = (-0.7).sp, color = palette.textPrimary),
    displayMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W800, fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-0.5).sp, color = palette.textPrimary),
    displaySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W700, fontSize = 24.sp, lineHeight = 31.sp, letterSpacing = (-0.3).sp, color = palette.textPrimary),
    headlineLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 27.sp, color = palette.textPrimary),
    headlineMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W700, fontSize = 17.sp, lineHeight = 24.sp, color = palette.textPrimary),
    headlineSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W600, fontSize = 15.sp, lineHeight = 20.sp, color = palette.textPrimary),
    titleLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W600, fontSize = 15.sp, lineHeight = 20.sp, color = palette.textPrimary),
    titleMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 19.sp, color = palette.textPrimary),
    titleSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W500, fontSize = 12.sp, lineHeight = 17.sp, color = palette.textSecondary),
    bodyLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 20.sp, color = palette.textPrimary),
    bodyMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 17.sp, color = palette.textSecondary),
    bodySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W400, fontSize = 11.sp, lineHeight = 14.sp, color = palette.textMuted),
    labelLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W600, fontSize = 13.sp, lineHeight = 17.sp, color = palette.textPrimary),
    labelMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.W600, fontSize = 11.sp, lineHeight = 15.sp, color = palette.textSecondary),
)

@Composable
fun JusPlayerTvTheme(
    pureBlack: Boolean = false,
    accentColor: Color = MobileMaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    val fontFamily = LocalArchiveTuneFontFamily.current
    val basePalette = if (pureBlack) TvOledPalette else TvDarkPalette
    val palette = remember(basePalette, accentColor) {
        basePalette.copy(accentRed = accentColor)
    }

    val colorScheme = darkColorScheme(
        primary = palette.accentRed,
        onPrimary = Color.Black,
        primaryContainer = palette.surfaceVariant,
        onPrimaryContainer = palette.textPrimary,
        secondary = palette.accentPink,
        onSecondary = Color.Black,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceVariant,
        onSurfaceVariant = palette.textSecondary,
        border = palette.borderSubtle,
    )

    val typography = remember(palette, fontFamily) {
        createTvTypography(palette, fontFamily)
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity) {
        Density(density = baseDensity.density, fontScale = baseDensity.fontScale)
    }

    CompositionLocalProvider(
        LocalTvColors provides palette,
        LocalTvFontFamily provides fontFamily,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
