package moe.rukamori.archivetune.ui.tv.display

import android.app.Activity
import android.os.Build
import android.view.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import kotlin.math.abs

/**
 * Coordinates TV display refresh-rate selection driven by JusPlayer Android's DataStore preference.
 */
object TvRefreshRateController {
    private const val TAG = "TvRefreshRate"

    private val _capabilities = MutableStateFlow<TvDisplayCapabilities?>(null)
    val capabilities: StateFlow<TvDisplayCapabilities?> = _capabilities.asStateFlow()

    private var forceHighRefreshRate: Boolean = false

    fun refreshCapabilities(activity: Activity) {
        val display = currentDisplay(activity)
        _capabilities.value = TvDisplayCapabilitiesReader.readCapabilities(display)
    }

    fun applyPreference(activity: Activity, highRefreshRate: Boolean) {
        forceHighRefreshRate = highRefreshRate
        val pref = if (highRefreshRate) TvRefreshRatePreference.ULTRA_120 else TvRefreshRatePreference.SYSTEM_AUTO
        apply(activity, pref, targetVideoFps = null)
    }

    fun matchMediaFrameRate(activity: Activity, videoFps: Float?) {
        val pref = if (forceHighRefreshRate) TvRefreshRatePreference.ULTRA_120 else TvRefreshRatePreference.SYSTEM_AUTO
        apply(activity, pref, videoFps)
    }

    fun resetToDefault(activity: Activity) {
        forceHighRefreshRate = false
        apply(activity, TvRefreshRatePreference.SMOOTH_60, targetVideoFps = null)
    }

    private fun currentDisplay(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        }

    private fun apply(
        activity: Activity,
        preference: TvRefreshRatePreference,
        targetVideoFps: Float?,
    ) {
        val display = currentDisplay(activity) ?: return
        val caps = TvDisplayCapabilitiesReader.readCapabilities(display)
        _capabilities.value = caps

        val sameResModes = caps.supportedModes.filter {
            it.physicalWidth == caps.currentPhysicalWidth && it.physicalHeight == caps.currentPhysicalHeight
        }

        val targetModeId = when (preference) {
            TvRefreshRatePreference.ULTRA_120 -> caps.compatible120ModeId ?: sameResModes.maxByOrNull { it.refreshRate }?.id
            TvRefreshRatePreference.SMOOTH_60 -> caps.compatible60ModeId
            TvRefreshRatePreference.SYSTEM_AUTO -> {
                if (targetVideoFps != null && targetVideoFps > 0f) {
                    sameResModes.closestTo(targetVideoFps, 0.5f)?.id
                        ?: sameResModes.closestTo(targetVideoFps * 2f, 0.5f)?.id
                } else {
                    null
                }
            }
        } ?: return

        if (targetModeId != caps.currentModeId) {
            val lp = activity.window.attributes
            if (lp.preferredDisplayModeId != targetModeId) {
                lp.preferredDisplayModeId = targetModeId
                activity.window.attributes = lp
                Timber.tag(TAG).d("Switched TV display mode to id=%d", targetModeId)
            }
        }
    }

    private fun List<TvDisplayMode>.closestTo(targetHz: Float, tolerance: Float): TvDisplayMode? =
        filter { abs(it.refreshRate - targetHz) <= tolerance }
            .minByOrNull { abs(it.refreshRate - targetHz) }

    fun onDisplayChanged(activity: Activity, @Suppress("UNUSED_PARAMETER") display: Display?) {
        refreshCapabilities(activity)
    }
}
