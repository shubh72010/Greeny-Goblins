package moe.rukamori.archivetune.wear

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.json.JSONObject

/** Data Layer path the phone publishes player customisation to (see WatchPlayerConfigSender). */
const val WATCH_PLAYER_CONFIG_PATH = "/jusplayer/watch-player-config"

/** A paired device the phone can currently reach over the Data Layer. */
data class ConnectedDevice(val name: String, val nearby: Boolean)

/** Data Layer path the watch publishes its now-playing state to (phone preview). */
const val NOW_PLAYING_PATH = "/jusplayer/now-playing"

/** What the watch is currently playing, mirrored to the phone for the preview. */
data class NowPlayingInfo(
    val title: String = "",
    val artist: String = "",
    val artworkUrl: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

/** Watch player faces (Svartifoss names). */
enum class WatchFace { MINIMAL, CLASSIC, EXPRESSIVE, POSTER, STUDIO }

/**
 * Colour treatment (Svartifoss vocabulary): how the accent is derived from
 * the cover palette. EXPRESSIVE is Svartifoss's "Album palette" (default);
 * the Material-family names are HSL approximations of their HCT engines.
 */
enum class WatchColorTreatment {
    FOLLOW, NORMAL, DESATURATED, EXPRESSIVE, COMPLEMENTARY, TRIADIC,
    ANALOGOUS, MONOCHROME, DUOTONE, MATERIAL_YOU, VIVID, TRUE_COLOR, SUBTLE,
}

/** How much the cover fills the screen is dimmed/art-filtered (Svartifoss album art styles). */
enum class WatchAlbumArtStyle { COVER, BLUR, BLACK_AND_WHITE, BLURRED_BLACK_AND_WHITE, MESH }

/** Watch typeface choice (minSdk-safe families only). */
enum class WatchTypeface { SF_PRO, POPPINS, SYSTEM, SERIF, MONOSPACE }

/** Always-on rendering (Svartifoss FOLLOW / MINIMAL, plus OFF). */
enum class WatchAlwaysOn { FOLLOW, MINIMAL, OFF }

/** How much the background is dimmed under the text block. */
enum class WatchDimLevel { LIGHT, MEDIUM, HEAVY }

/** Title scale on the watch player. */
enum class WatchTitleSize { SMALL, MEDIUM, LARGE }

/**
 * Svartifoss-style watch player customisation, edited on the phone
 * (Settings → Watch appearance) and pushed to the watch over the Data Layer.
 * Defaults are the shipped Svartifoss-Classic look.
 */
data class WatchPlayerConfig(
    val face: WatchFace = WatchFace.CLASSIC,
    val treatment: WatchColorTreatment = WatchColorTreatment.EXPRESSIVE,
    val pickedColorHex: String = "#FA2D48",
    val dim: WatchDimLevel = WatchDimLevel.MEDIUM,
    val artStyle: WatchAlbumArtStyle = WatchAlbumArtStyle.COVER,
    val typeface: WatchTypeface = WatchTypeface.SF_PRO,
    val alwaysOn: WatchAlwaysOn = WatchAlwaysOn.FOLLOW,
    val showRing: Boolean = true,
    val showTime: Boolean = true,
    val showArtist: Boolean = true,
    val titleSize: WatchTitleSize = WatchTitleSize.MEDIUM,
) {
    /**
     * Accent colour for [paletteAccent] (the cover's tuned vibrant) after this
     * config's treatment. Lightness is lifted into the legible band at the end.
     */
    fun accentColor(paletteAccent: Color): Color {
        val base = when (treatment) {
            WatchColorTreatment.NORMAL -> runCatching {
                Color(android.graphics.Color.parseColor(pickedColorHex))
            }.getOrDefault(Color(0xFFFA2D48))
            else -> paletteAccent
        }
        return when (treatment) {
            WatchColorTreatment.FOLLOW,
            WatchColorTreatment.EXPRESSIVE,
            WatchColorTreatment.NORMAL,
            -> base.lightenedForWatch()
            WatchColorTreatment.DESATURATED -> base.shifted(satFactor = 0.45f).lightenedForWatch()
            WatchColorTreatment.VIVID -> base.shifted(satFactor = 1.5f, lightness = 0.55f)
            WatchColorTreatment.TRUE_COLOR -> base.lightenedForWatch()
            WatchColorTreatment.SUBTLE -> base.shifted(satFactor = 0.25f, lightness = 0.62f)
            WatchColorTreatment.MATERIAL_YOU -> base.shifted(satCap = 0.5f, lightness = 0.62f)
            WatchColorTreatment.COMPLEMENTARY -> base.shifted(hueShift = 180f).lightenedForWatch()
            WatchColorTreatment.TRIADIC -> base.shifted(hueShift = 120f).lightenedForWatch()
            WatchColorTreatment.ANALOGOUS -> base.shifted(hueShift = 30f).lightenedForWatch()
            WatchColorTreatment.MONOCHROME -> base.shifted(satFactor = 0f, lightness = 0.68f)
            WatchColorTreatment.DUOTONE -> base.shifted(hueShift = 180f, satFactor = 0.6f).lightenedForWatch()
        }
    }

    /** Scrim alpha over cover art for the chosen dim level. */
    val dimAlpha: Float
        get() = when (dim) {
            WatchDimLevel.LIGHT -> 0.22f
            WatchDimLevel.MEDIUM -> 0.38f
            WatchDimLevel.HEAVY -> 0.58f
        }

    fun toJson(): String = JSONObject()
        .put("face", face.name)
        .put("treatment", treatment.name)
        .put("picked", pickedColorHex)
        .put("dim", dim.name)
        .put("art", artStyle.name)
        .put("font", typeface.name)
        .put("aod", alwaysOn.name)
        .put("ring", showRing)
        .put("time", showTime)
        .put("artist", showArtist)
        .put("title", titleSize.name)
        .toString()

    companion object {
        fun decode(json: String?): WatchPlayerConfig {
            if (json.isNullOrBlank()) return WatchPlayerConfig()
            return runCatching {
                val obj = JSONObject(json)
                if (obj.has("face")) {
                    WatchPlayerConfig(
                        face = obj.optString("face").toEnumOrDefault(WatchFace.CLASSIC),
                        treatment = obj.optString("treatment").toEnumOrDefault(WatchColorTreatment.EXPRESSIVE),
                        pickedColorHex = obj.optString("picked", "#FA2D48"),
                        dim = obj.optString("dim").toEnumOrDefault(WatchDimLevel.MEDIUM),
                        artStyle = obj.optString("art").toEnumOrDefault(WatchAlbumArtStyle.COVER),
                        typeface = obj.optString("font").toEnumOrDefault(WatchTypeface.SF_PRO),
                        alwaysOn = obj.optString("aod").toEnumOrDefault(WatchAlwaysOn.FOLLOW),
                        showRing = obj.optBoolean("ring", true),
                        showTime = obj.optBoolean("time", true),
                        showArtist = obj.optBoolean("artist", true),
                        titleSize = obj.optString("title").toEnumOrDefault(WatchTitleSize.MEDIUM),
                    )
                } else {
                    // v1 payloads (accent/artwork keys) from the first settings round.
                    val legacyAccent = obj.optString("accent", "ARTWORK")
                    val (treatment, picked) = when (legacyAccent) {
                        "WHITE" -> WatchColorTreatment.NORMAL to "#FFFFFF"
                        "RED" -> WatchColorTreatment.NORMAL to "#FA2D48"
                        else -> WatchColorTreatment.EXPRESSIVE to "#FA2D48"
                    }
                    WatchPlayerConfig(
                        treatment = treatment,
                        pickedColorHex = picked,
                        dim = obj.optString("dim").toEnumOrDefault(WatchDimLevel.MEDIUM),
                        artStyle = if (obj.optString("artwork") == "MESH_ONLY") {
                            WatchAlbumArtStyle.MESH
                        } else {
                            WatchAlbumArtStyle.COVER
                        },
                        showRing = obj.optBoolean("ring", true),
                        titleSize = obj.optString("title").toEnumOrDefault(WatchTitleSize.MEDIUM),
                    )
                }
            }.getOrDefault(WatchPlayerConfig())
        }

        private inline fun <reified T : Enum<T>> String.toEnumOrDefault(default: T): T =
            enumValues<T>().firstOrNull { it.name == this } ?: default
    }
}

/** Palette accent lifted to a lightness that survives the scrim. */
fun Color.lightenedForWatch(): Color = shifted(lightnessRange = 0.55f..0.72f)

fun Color.shifted(
    hueShift: Float = 0f,
    satFactor: Float = 1f,
    satCap: Float = 1f,
    lightness: Float? = null,
    lightnessRange: ClosedFloatingPointRange<Float>? = null,
): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[0] = (hsl[0] + hueShift + 360f) % 360f
    hsl[1] = (hsl[1] * satFactor).coerceAtMost(satCap)
    if (lightness != null) hsl[2] = lightness
    if (lightnessRange != null) hsl[2] = hsl[2].coerceIn(lightnessRange)
    return Color(ColorUtils.HSLToColor(hsl))
}
