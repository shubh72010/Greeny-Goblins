package moe.rukamori.archivetune.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WearModelsAndProtocolTest {
    @Test
    fun watchOutputDefaultsAreSafe() {
        val output = WatchOutputState()
        assertFalse(output.available)
        assertFalse(output.connected)
        assertFalse(output.active)
        assertFalse(output.transferring)
        assertEquals(0.8f, output.watchVolume, 0.001f)
    }

    @Test
    fun sharedProtocolVisibleToPhoneModule() {
        val encoded = WearProtocol.encodeCommand(WearProtocol.CMD_PLAY_INDEX, longArg = 3L)
        val decoded = WearProtocol.decodeCommand(encoded)
        assertEquals(WearProtocol.CMD_PLAY_INDEX, decoded?.cmd)
        assertEquals(3L, decoded?.longArg)
    }
}
