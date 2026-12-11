/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.queues.consensusWinner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoConsensusTest {
    @Test
    fun commonCandidateWinsByDistinctVotes() {
        val win =
            consensusWinner(
                lists =
                    listOf(
                        listOf("a", "x"),
                        listOf("x", "a"),
                        listOf("b", "x"),
                        listOf("c"),
                        listOf("d"),
                    ),
                excludedIds = emptySet(),
                idOf = { it },
            )

        assertEquals("x", win?.item)
        assertEquals(3, win?.votes)
    }

    @Test
    fun duplicatesWithinOneListCountOnce() {
        // x appears 3 times but in a single list: 1 vote. y in 2 lists wins.
        val win =
            consensusWinner(
                lists =
                    listOf(
                        listOf("x", "x", "x"),
                        listOf("y"),
                        listOf("y", "z"),
                    ),
                excludedIds = emptySet(),
                idOf = { it },
            )

        assertEquals("y", win?.item)
        assertEquals(2, win?.votes)
    }

    @Test
    fun belowThresholdReturnsNull() {
        val win =
            consensusWinner(
                lists = listOf(listOf("a"), listOf("b"), listOf("c")),
                excludedIds = emptySet(),
                idOf = { it },
            )

        assertNull(win)
    }

    @Test
    fun excludedSeedsNeverWin() {
        val win =
            consensusWinner(
                lists =
                    listOf(
                        listOf("seed", "x"),
                        listOf("seed", "x"),
                        listOf("seed"),
                    ),
                excludedIds = setOf("seed"),
                idOf = { it },
            )

        assertEquals("x", win?.item)
    }

    @Test
    fun tieBreaksByLowestRankSumThenEarliestAppearance() {
        val byRankSum =
            consensusWinner(
                lists =
                    listOf(
                        listOf("a", "p", "q", "r", "s", "b"),
                        listOf("p", "b"),
                    ),
                excludedIds = emptySet(),
                idOf = { it },
            )
        // p and b both have 2 votes; p rank-sum 1+0=1 beats b rank-sum 5+1=6
        assertEquals("p", byRankSum?.item)

        val byRank =
            consensusWinner(
                lists =
                    listOf(
                        listOf("a", "x", "b"),
                        listOf("b", "y", "a"),
                    ),
                excludedIds = emptySet(),
                idOf = { it },
            )
        // a: ranks 0+2=2, b: ranks 2+0=2 -> tie on votes and rank sum, a seen first
        assertEquals("a", byRank?.item)
        assertEquals(2, byRank?.rankSum)
    }

    @Test
    fun blankIdsIgnoredAndIdsTrimmed() {
        val win =
            consensusWinner(
                lists =
                    listOf(
                        listOf("", " x "),
                        listOf("x"),
                    ),
                excludedIds = emptySet(),
                idOf = { it },
            )

        assertEquals(" x ", win?.item)
        assertEquals(2, win?.votes)
    }
}
