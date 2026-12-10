package moe.rukamori.archivetune

import moe.rukamori.archivetune.db.entities.ListeningBySlot
import moe.rukamori.archivetune.viewmodels.wrappedMonthlyPlayTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WrappedMonthlyPlayTimeTest {
    @Test
    fun `missing months are zero and order is by slot`() {
        val months =
            wrappedMonthlyPlayTime(
                listOf(
                    ListeningBySlot(slot = 11, timeListened = 500L),
                    ListeningBySlot(slot = 0, timeListened = 100L),
                    ListeningBySlot(slot = 5, timeListened = 300L),
                ),
            )

        assertEquals(12, months.size)
        assertEquals(100L, months[0])
        assertEquals(0L, months[1])
        assertEquals(300L, months[5])
        assertEquals(500L, months[11])
    }

    @Test
    fun `empty slots produce twelve zero months`() {
        assertEquals(List(12) { 0L }, wrappedMonthlyPlayTime(emptyList()))
    }
}
