package moe.rukamori.archivetune.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearProtocolTest {
    @Test
    fun commandEncodeDecodeRoundTrip() {
        val seekBytes = WearProtocol.encodeCommand(WearProtocol.CMD_SEEK, longArg = 92_450L)
        val seek = WearProtocol.decodeCommand(seekBytes)
        assertNotNull(seek)
        assertEquals(WearProtocol.CMD_SEEK, seek?.cmd)
        assertEquals(92_450L, seek?.longArg)

        val volBytes = WearProtocol.encodeCommand(WearProtocol.CMD_VOLUME, floatArg = 0.65f)
        val vol = WearProtocol.decodeCommand(volBytes)
        assertNotNull(vol)
        assertEquals(WearProtocol.CMD_VOLUME, vol?.cmd)
        assertEquals(0.65f, vol?.floatArg ?: 0f, 0.001f)

        assertNull(WearProtocol.decodeCommand("{}".encodeToByteArray()))
        assertNull(WearProtocol.decodeCommand("not-json".encodeToByteArray()))
    }

    @Test
    fun queueEncodeDecodeRespectsMaxItems() {
        val items =
            (0 until 60).map { idx ->
                WearProtocol.QueueItem(
                    index = idx,
                    mediaId = "id_$idx",
                    title = "Track $idx",
                    artist = "Artist $idx",
                    durationMs = 180_000L + idx,
                    isCurrent = idx == 4,
                )
            }
        val decoded = WearProtocol.decodeQueue(WearProtocol.encodeQueue(items))
        assertEquals(WearProtocol.MAX_QUEUE_ITEMS, decoded.size)
        assertEquals("id_4", decoded[4].mediaId)
        assertTrue(decoded[4].isCurrent)
        assertEquals(180_004L, decoded[4].durationMs)
    }

    @Test
    fun outputsEncodeDecodeRoundTrip() {
        val routes =
            listOf(
                WearProtocol.OutputRoute("1", "Phone speaker", WearProtocol.OUTPUT_PHONE_SPEAKER, false),
                WearProtocol.OutputRoute("2", "WH-1000XM5", WearProtocol.OUTPUT_BLUETOOTH, false),
                WearProtocol.OutputRoute("wear_watch", "Pixel Watch", WearProtocol.OUTPUT_WATCH, true),
            )
        val decoded = WearProtocol.decodeOutputs(WearProtocol.encodeOutputs(routes))
        assertEquals(routes, decoded)
    }

    @Test
    fun speakerMessageRoundTrip() {
        val msg =
            WearProtocol.SpeakerMessage(
                action = WearProtocol.SPEAKER_START,
                mediaId = "dQw4w9WgXcQ",
                title = "Track Title",
                artist = "The Artist",
                mimeType = "audio/mp4",
                positionMs = 12_000L,
                durationMs = 215_000L,
                playWhenReady = true,
                volume = 0.75f,
            )
        val decoded = WearProtocol.decodeSpeakerMessage(WearProtocol.encodeSpeakerMessage(msg))
        assertNotNull(decoded)
        assertEquals(msg.action, decoded?.action)
        assertEquals(msg.mediaId, decoded?.mediaId)
        assertEquals(msg.title, decoded?.title)
        assertEquals(msg.positionMs, decoded?.positionMs)
        assertEquals(msg.durationMs, decoded?.durationMs)
        assertEquals(msg.volume, decoded?.volume ?: 0f, 0.001f)
    }

    @Test
    fun watchPingRoundTrip() {
        val encoded =
            WearProtocol.encodeWatchPing(
                action = WearProtocol.WATCH_PONG,
                versionName = "15.1.0",
                versionCode = 143L,
            )
        val decoded = WearProtocol.decodeWatchPing(encoded)
        assertNotNull(decoded)
        assertEquals(WearProtocol.WATCH_PONG, decoded?.first)
        assertEquals("15.1.0", decoded?.second)
        assertEquals(143L, decoded?.third)
    }
}
