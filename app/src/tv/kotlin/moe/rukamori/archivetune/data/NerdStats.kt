package moe.rukamori.archivetune.data

import kotlinx.coroutines.flow.MutableStateFlow

/** Stream facts for the TV quality line/nerd stats, filled by the playback bridge from the DB format row. */
object NerdStats {
    val current = MutableStateFlow<Snapshot?>(null)

    data class Snapshot(
        val isDolbyAtmos: Boolean = false,
        val isHiRes: Boolean = false,
        val isLossless: Boolean = false,
        val mimeType: String? = null,
        val sampleRateHz: Int? = null,
        val bitDepth: Int? = null,
        val bitrateKbps: Int? = null,
        val sourceName: String? = null,
    )
}
