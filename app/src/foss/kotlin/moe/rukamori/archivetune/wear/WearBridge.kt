/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import moe.rukamori.archivetune.playback.MusicService

/** FOSS no-op implementation of [WearBridge] (Play Services Wearable is GMS-only). */
object WearBridge {
    val available: Boolean = false
    val watchSession: StateFlow<Boolean> = MutableStateFlow(false)
    val watchOutput: StateFlow<WatchOutputState> = MutableStateFlow(WatchOutputState())

    @Suppress("UNUSED_PARAMETER")
    fun ensureInitialized(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun attachService(service: MusicService) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun detachService(service: MusicService) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun onPlaybackStateChanged(snapshot: WearPlaybackSnapshot? = null) = Unit

    fun onQueueChanged() = Unit

    fun onOutputsChanged() = Unit

    @Suppress("UNUSED_PARAMETER")
    fun refreshWatchOutput(context: Context) = Unit

    fun selectWatchOutput() = Unit

    @Suppress("UNUSED_PARAMETER")
    fun leaveWatchOutput(resumePhonePlayback: Boolean = true) = Unit

    fun toggleWatchSpeakerPlayPause() = Unit

    @Suppress("UNUSED_PARAMETER")
    fun seekWatchSpeaker(positionMs: Long) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun streamCurrentToWatch(playWhenReady: Boolean = true, startPositionMs: Long = 0L) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun setWatchVolume(fraction: Float) = Unit
}
