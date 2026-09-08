package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.ContentVersion
import java.util.concurrent.ConcurrentHashMap

/**
 * An immutable, loaded content set — everything static a game is bound to.
 *
 * Milestone-1 step 1 carries the [board] only. Later build steps add
 * `investigators`, `monsters`, `ancientOnes`, `gateMarkers`, and the card decks;
 * a game stores its [ContentVersion] so an in-progress game keeps the content it
 * started with.
 */
data class Content(
    val version: ContentVersion,
    val board: Board,
)

/**
 * Loads and caches content sets by id. Content is loaded once per set and shared
 * — it is deeply immutable, so sharing across games is safe.
 */
object ContentRegistry {

    private val cache = ConcurrentHashMap<String, Content>()

    fun load(setId: String = "base"): Content =
        cache.getOrPut(setId) { ContentLoader.load(setId) }

    /** Drops the cache — for tests that reload after changing a resource. */
    fun clear() = cache.clear()
}
