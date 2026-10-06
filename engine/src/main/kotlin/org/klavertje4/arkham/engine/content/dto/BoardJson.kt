package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.Serializable

/**
 * Wire shape of `content/<set>/board.json`, mapped into the immutable
 * [org.klavertje4.arkham.engine.content.Board] model by
 * [org.klavertje4.arkham.engine.content.ContentLoader].
 *
 * Kept deliberately close to how a human authors the file:
 * - street↔location adjacency is implied by nesting locations under a
 *   neighborhood (no need to spell out every edge);
 * - an Other World's two areas are implied (`<id>-1`, `<id>-2`);
 * - only street↔street connections and monster-movement arrows are listed
 *   explicitly, in [streetConnections] and [LocationJson.arrowToStreet].
 *
 * [review] carries free-text notes on how the data was verified against the
 * physical board, and anything that still needs checking.
 */
@Serializable
data class BoardJson(
    val version: String,
    val cityLimits: List<CityLimitJson>,
    val neighborhoods: List<NeighborhoodJson>,
    val otherWorlds: List<OtherWorldJson>,
    val streetConnections: List<StreetConnectionJson> = emptyList(),
    val review: List<String> = emptyList(),
)

@Serializable
data class CityLimitJson(
    val id: String,
    val name: String,
    /** One of `SKY`, `OUTSKIRTS`, `LOST_IN_TIME_AND_SPACE`. */
    val kind: String,
)

@Serializable
data class NeighborhoodJson(
    val id: String,
    val name: String,
    val locationDeckId: String,
    val street: StreetJson,
    val locations: List<LocationJson>,
)

@Serializable
data class StreetJson(
    val id: String,
    val name: String,
)

@Serializable
data class LocationJson(
    val id: String,
    val name: String,
    /** One of `STABLE`, `UNSTABLE`. */
    val stability: String,
    /**
     * Colours of the monster-movement arrow leading from this location out to
     * its street. Empty until transcribed from the board.
     */
    val arrowToStreet: List<String> = emptyList(),
    /** The terror level at which this shop closes, if it is one. */
    val closesAtTerror: Int? = null,
)

@Serializable
data class OtherWorldJson(
    val id: String,
    val name: String,
    /** Any of `BLUE`, `GREEN`, `RED`, `YELLOW`. */
    val encounterSymbols: List<String>,
)

@Serializable
data class StreetConnectionJson(
    val a: String,
    val b: String,
    /** Movement-arrow colours for a monster leaving [a] towards [b]. */
    val arrowsFromA: List<String> = emptyList(),
    /** Movement-arrow colours for a monster leaving [b] towards [a]. */
    val arrowsFromB: List<String> = emptyList(),
)
