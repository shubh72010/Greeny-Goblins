/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.playback.queues

import androidx.media3.common.MediaItem
import moe.rukamori.archivetune.extensions.ExtraIsMusicVideo
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.containsBlockedTitleWord
import moe.rukamori.archivetune.models.MediaMetadata

interface Queue {
    val preloadItem: MediaMetadata?

    suspend fun getInitialStatus(): Status

    fun shouldExpandToFullQueueWhenAutoLoadMoreDisabled(): Boolean = false

    fun hasNextPage(): Boolean

    suspend fun nextPage(): List<MediaItem>

    data class Status(
        val title: String?,
        val items: List<MediaItem>,
        val mediaItemIndex: Int,
        val position: Long = 0L,
    ) {
        fun filterExplicit(enabled: Boolean = true) =
            if (enabled) {
                filterItems { it.metadata?.explicit != true }
            } else {
                this
            }

        fun filterVideo(enabled: Boolean = true) =
            if (enabled) {
                filterItems { it.mediaMetadata.extras?.getBoolean(ExtraIsMusicVideo, false) != true }
            } else {
                this
            }

        fun filterBlockedTitles(enabled: Boolean = true) =
            if (enabled) {
                filterItems { it.metadata?.title?.containsBlockedTitleWord() != true }
            } else {
                this
            }

        private inline fun filterItems(keep: (MediaItem) -> Boolean): Status {
            if (items.isEmpty()) return this

            val currentIndex = mediaItemIndex.coerceIn(items.indices)
            var filteredIndex = 0
            val filteredItems =
                buildList(items.size) {
                    items.forEachIndexed { index, item ->
                        if (keep(item)) {
                            if (index < currentIndex) {
                                filteredIndex++
                            }
                            add(item)
                        }
                    }
                }

            if (filteredItems.isEmpty()) {
                return copy(items = emptyList(), mediaItemIndex = 0)
            }

            return copy(
                items = filteredItems,
                mediaItemIndex = filteredIndex.coerceIn(filteredItems.indices),
            )
        }
    }
}

fun List<MediaItem>.filterExplicit(enabled: Boolean = true) =
    if (enabled) {
        filterNot {
            it.metadata?.explicit == true
        }
    } else {
        this
    }

fun List<MediaItem>.filterVideo(enabled: Boolean = true) =
    if (enabled) {
        filterNot {
            it.mediaMetadata.extras?.getBoolean(ExtraIsMusicVideo, false) == true
        }
    } else {
        this
    }

fun List<MediaItem>.filterBlockedTitles(enabled: Boolean = true) =
    if (enabled) {
        filterNot {
            it.metadata?.title?.containsBlockedTitleWord() == true
        }
    } else {
        this
    }

/**
 * `SONG -> YT queue -> cached-only match -> first [window] upcoming all-cached -> rest as before`.
 *
 * Items up to and including [currentIndex] stay untouched. The upcoming window is filled with
 * cached songs in this order: cached ones already in the window, cached ones pulled from beyond
 * it in the YT queue, then [fillItems] (cached-library songs not in the YT queue at all — the
 * initial YT page alone rarely holds [window] cached songs). Non-cached window items are
 * deferred behind the filled window; the rest of the YT queue keeps its original order and
 * nothing from it is dropped. If even [fillItems] runs short, deferred items fill the remainder.
 */
fun <T> List<T>.prioritizeCachedInFirstUpcoming(
    currentIndex: Int,
    cachedIds: Set<String>,
    window: Int = 15,
    fillItems: List<T> = emptyList(),
    idOf: (T) -> String,
): List<T> {
    if (isEmpty() || cachedIds.isEmpty() || window <= 0) return this

    val headEnd = currentIndex.coerceIn(indices) + 1
    val head = take(headEnd)
    val upcoming = drop(headEnd)
    if (upcoming.isEmpty() && fillItems.isEmpty()) return this

    val cachedInWindow = upcoming.take(window).filter { idOf(it).trim() in cachedIds }
    val deferred = upcoming.take(window).filterNot { idOf(it).trim() in cachedIds }

    var toPull = window - cachedInWindow.size
    val pulled = ArrayList<T>()
    val remainingBeyond = ArrayList<T>()
    if (upcoming.size > window) {
        for (item in upcoming.drop(window)) {
            if (toPull > 0 && idOf(item).trim() in cachedIds) {
                pulled += item
                toPull--
            } else {
                remainingBeyond += item
            }
        }
    }

    val stillNeeded = window - cachedInWindow.size - pulled.size
    val fill =
        if (stillNeeded > 0 && fillItems.isNotEmpty()) {
            val existingIds = (head + upcoming).mapTo(HashSet()) { idOf(it).trim() }
            fillItems
                .filter { idOf(it).trim() in cachedIds && idOf(it).trim() !in existingIds }
                .distinctBy { idOf(it).trim() }
                .take(stillNeeded)
        } else {
            emptyList()
        }

    if (pulled.isEmpty() && fill.isEmpty()) return this

    return head + cachedInWindow + pulled + fill + deferred + remainingBeyond
}

data class AutoConsensusRec(
    val rank: Int,
    val id: String,
    val title: String,
    val votes: Int,
)

data class AutoConsensusVoter(
    val seedId: String,
    val seedTitle: String,
    val recs: List<AutoConsensusRec>,
)

/** Debug-only snapshot of the last auto-consensus run, for the debug table UI. */
data class AutoConsensusSnapshot(
    val outcome: String,
    val fully: Int,
    val partial: Int,
    val uncached: Int,
    val voters: List<AutoConsensusVoter> = emptyList(),
    val winnerId: String? = null,
    val winnerTitle: String = "",
    val votes: Int = 0,
    val rankSum: Int = 0,
    val histogram: Map<Int, Int> = emptyMap(),
    val promotedFrom: Int = -1,
    val playsAt: Int = -1,
)

data class ConsensusWin<T>(
    val item: T,
    val votes: Int,
    val rankSum: Int,
    val voteHistogram: Map<Int, Int>,
)

/**
 * Consensus pick across recommendation lists (autoplay for the current song
 * plus autoplay for the next few upcoming songs). A candidate scores one
 * vote per distinct list containing it (best rank kept per list); the winner
 * needs at least 2 votes, tie-broken by lowest rank-sum, then earliest
 * appearance. Ids in [excludedIds] (the voter seeds and the played head)
 * never win. Returns null when nothing reaches the threshold.
 */
fun <T> consensusWinner(
    lists: List<List<T>>,
    excludedIds: Set<String>,
    idOf: (T) -> String,
): ConsensusWin<T>? {
    val excluded = excludedIds.mapTo(HashSet()) { it.trim() }

    class Score(
        var votes: Int = 0,
        var rankSum: Int = 0,
        var firstSeen: Int = 0,
        var item: T? = null,
    )

    val scores = LinkedHashMap<String, Score>()
    var order = 0
    for (list in lists) {
        val seenInList = HashSet<String>()
        list.forEachIndexed { rank, item ->
            val id = idOf(item).trim()
            if (id.isEmpty() || id in excluded || !seenInList.add(id)) return@forEachIndexed
            val score = scores.getOrPut(id) { Score(firstSeen = order++, item = item) }
            score.votes++
            score.rankSum += rank
        }
    }
    val winner =
        scores.values.filter { it.votes >= 2 }.maxWithOrNull(
            compareBy<Score> { it.votes }
                .thenByDescending { it.rankSum }
                .thenByDescending { it.firstSeen },
        ) ?: return null
    @Suppress("UNCHECKED_CAST")
    return ConsensusWin(
        item = winner.item as T,
        votes = winner.votes,
        rankSum = winner.rankSum,
        voteHistogram = scores.values.groupingBy { it.votes }.eachCount().toSortedMap(),
    )
}
