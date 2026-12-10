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
