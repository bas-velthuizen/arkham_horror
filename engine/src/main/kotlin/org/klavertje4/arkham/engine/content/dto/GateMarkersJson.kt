package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.Serializable

/** JSON shape of `content/<set>/gate-markers.json`: one entry per physical marker. */
@Serializable
data class GateMarkersJson(
    val gateMarkers: List<GateMarkerJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class GateMarkerJson(
    val id: String,
    val otherWorld: String,
    val closeModifier: Int,
    /** A `DimensionSymbol` name. */
    val dimension: String,
)
