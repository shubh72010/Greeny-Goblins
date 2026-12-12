// Structure ported from BitChord for Wear OS (https://github.com/kushagrasinghx/BitChord) — GPL-3.0.
// Palette/type mirror the JusPlayer family: TvDarkPalette + TvGlass (ui/tv/theme/TvTheme.kt),
// so the watch reads as the same app as phone and TV — plum-black canvas, plum-tinted
// surfaces with hairline borders, white as primary, AppleRed reserved for playing/liked.
package moe.rukamori.archivetune.ui.wear.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import moe.rukamori.archivetune.R

/**
 * SF Pro Display, as on phone and TV — subset weights only for the watch.
 * Heavy (W800) is the family's display weight (TV displayLarge/heroTitle).
 */
val SFPro = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

/** TvGlass.AppleRed: playing state, liked, scrub — and nothing much else. */
val AccentRed = Color(0xFFFA2D48)

/** TvDarkPalette.textSecondary. */
val Secondary = Color(0xFFA0A0AB)

/** TvDarkPalette.surface — the grouped cell fill. */
val Cell = Color(0xFF17171E)

/** TvDarkPalette.surfaceVariant — the pressed cell fill. */
val CellPressed = Color(0xFF22222C)

/** TvDarkPalette.borderSubtle — the hairline around a cell. */
val Hairline = Color(0xFF282834)

/** TvDarkPalette.background. */
val WearBackground = Color(0xFF08080B)

/** The TV canvas gradient (TvDarkPalette.backgroundGradient), sized for a watch face. */
val WearCanvasBrush = Brush.verticalGradient(
    colors = listOf(Color(0xFF150D18), Color(0xFF0A090D), Color(0xFF050507)),
)

object WearType {
    val title = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W700, fontSize = 15.sp, letterSpacing = (-0.3).sp)
    val subtitle = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W400, fontSize = 13.sp, letterSpacing = (-0.1).sp)
    val header = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W800, fontSize = 17.sp, letterSpacing = (-0.4).sp)
    val row = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W600, fontSize = 14.sp, letterSpacing = (-0.15).sp)
    val rowSub = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W400, fontSize = 12.sp)
    val button = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W700, fontSize = 14.sp)
    val caption = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.4.sp)
}

@Composable
fun JusPlayerWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            background = WearBackground,
            onBackground = Color.White,
            surfaceContainer = Cell,
            onSurface = Color.White,
            onSurfaceVariant = Secondary,
        ),
        typography = Typography(defaultFontFamily = SFPro),
        content = content,
    )
}
