package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.InvestigatorId
import java.util.concurrent.ConcurrentHashMap

/**
 * An immutable, loaded content set — everything static a game is bound to.
 *
 * Carries the [board] and the [investigators] sheets. Later build steps add
 * `monsters`, `ancientOnes`, `gateMarkers`, and the card decks;
 * a game stores its [ContentVersion] so an in-progress game keeps the content it
 * started with.
 */
data class Content(
    val version: ContentVersion,
    val board: Board,
    val investigators: Map<InvestigatorId, Investigator>,
) {
    fun investigator(id: InvestigatorId): Investigator =
        investigators[id] ?: error("no investigator '${id.value}' in content ${version.value}")
}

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
