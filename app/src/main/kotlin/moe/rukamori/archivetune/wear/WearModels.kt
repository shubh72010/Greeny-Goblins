/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

data class WearPlaybackSnapshot(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
    val liked: Boolean,
    val volume: Float,
    val outputName: String,
    val outputType: String,
    val watchOutputActive: Boolean,
)

data class WatchEntry(
    val nodeId: String = "",
    val name: String = "",
    val isNearby: Boolean = false,
    val appInstalled: Boolean = false,
    val versionName: String = "",
    val versionCode: Long = 0L,
)

data class WatchOutputState(
    val available: Boolean = false,
    val connected: Boolean = false,
    val active: Boolean = false,
    val transferring: Boolean = false,
    val watchName: String = "",
    val watchVolume: Float = 0.8f,
    val watchIsPlaying: Boolean = false,
    val watchPositionMs: Long = 0L,
)

sealed class WatchUpdateState {
    data object Idle : WatchUpdateState()
    data class Transferring(val progress: Int = 0) : WatchUpdateState()
    data object Sent : WatchUpdateState()
    data class Error(val message: String) : WatchUpdateState()
}
