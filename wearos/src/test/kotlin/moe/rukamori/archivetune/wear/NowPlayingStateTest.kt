package moe.rukamori.archivetune.wear.data

import moe.rukamori.archivetune.wear.WearProtocol
import org.junit.Assert.assertEquals
import org.junit.Test

class NowPlayingStateTest {
    @Test
    fun pausedPlaybackHoldsPositionWithoutAdvancing() {
        val state =
            NowPlayingState(
                mediaId = "abc",
                title = "Song",
                isPlaying = false,
                positionMs = 30_000L,
                durationMs = 120_000L,
                speed = 1f,
                receivedAtElapsedMs = 1_000L,
            )
        assertEquals(30_000L, state.estimatedPositionMs(nowElapsedMs = 50_000L))
        assertEquals(0.25f, state.progressFraction(nowElapsedMs = 50_000L), 0.001f)
    }

    @Test
    fun activePlaybackAdvancesAndClampsToDuration() {
        val state =
            NowPlayingState(
                mediaId = "abc",
                title = "Song",
                isPlaying = true,
                positionMs = 30_000L,
                durationMs = 60_000L,
                speed = 1.5f,
                receivedAtElapsedMs = 10_000L,
                repeatMode = WearProtocol.REPEAT_OFF,
            )
        assertEquals(45_000L, state.estimatedPositionMs(nowElapsedMs = 20_000L))
        assertEquals(0.75f, state.progressFraction(nowElapsedMs = 20_000L), 0.001f)

        assertEquals(60_000L, state.estimatedPositionMs(nowElapsedMs = 100_000L))
        assertEquals(1.0f, state.progressFraction(nowElapsedMs = 100_000L), 0.001f)
    }
}
