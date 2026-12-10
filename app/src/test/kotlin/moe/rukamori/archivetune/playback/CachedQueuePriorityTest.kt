/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.queues.prioritizeCachedInFirstUpcoming
import org.junit.Assert.assertEquals
import org.junit.Test

class CachedQueuePriorityTest {
    private fun ids(n: Int) = (1..n).map { "s$it" }

    @Test
    fun pullsCachedFromBeyondWindowIntoFirst15Upcoming() {
        // current s1, upcoming s2..s21; cached beyond window: s18, s19, s20; in-window cached: s3
        val result =
            ids(21).prioritizeCachedInFirstUpcoming(
                currentIndex = 0,
                cachedIds = setOf("s3", "s18", "s19", "s20"),
                idOf = { it },
            )

        assertEquals(ids(21).toSet(), result.toSet()) // nothing dropped
        assertEquals("s1", result[0]) // current untouched
        assertEquals(listOf("s3", "s18", "s19", "s20"), result.subList(1, 5))
        // deferred non-cached from the window follow, then the rest in original order
        assertEquals("s2", result[5])
        assertEquals("s16", result[18])
        assertEquals(listOf("s17", "s21"), result.subList(19, 21))
    }

    @Test
    fun keepsHeadAndCurrentIndexUntouched() {
        val result =
            ids(21).prioritizeCachedInFirstUpcoming(
                currentIndex = 4,
                cachedIds = setOf("s21"),
                idOf = { it },
            )

        assertEquals(ids(5), result.subList(0, 5))
        assertEquals("s21", result[5])
    }

    @Test
    fun noOpWhenNothingCachedOrWindowAlreadyCached() {
        assertEquals(ids(21), ids(21).prioritizeCachedInFirstUpcoming(0, emptySet(), idOf = { it }))
        val cached = ids(16).toSet()
        assertEquals(ids(21), ids(21).prioritizeCachedInFirstUpcoming(0, cached, idOf = { it }))
    }

    @Test
    fun fillsWindowFromCachedLibraryWhenYtPageHasTooFewCached() {
        // Real-device case: 29-item YT page with only 1 cached song in/after the window.
        val result =
            ids(29).prioritizeCachedInFirstUpcoming(
                currentIndex = 0,
                cachedIds = setOf("s3", "x1", "x2", "x3"),
                fillItems = listOf("x1", "s3", "x2", "x1", "x3"),
                idOf = { it },
            )

        assertEquals(ids(29).toSet(), result.toSet() - setOf("x1", "x2", "x3")) // all YT songs kept
        assertEquals(listOf("s1", "s3", "x1", "x2", "x3", "s2"), result.subList(0, 6))
        assertEquals(32, result.size) // 29 YT + 3 fill
    }

    @Test
    fun noOpWhenNoCachedBeyondWindow() {
        // only in-window cached songs: order stays exactly as YouTube gave it
        assertEquals(ids(21), ids(21).prioritizeCachedInFirstUpcoming(0, setOf("s3"), idOf = { it }))
    }
}
