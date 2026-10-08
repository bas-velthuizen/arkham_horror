package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.Serializable

/** JSON shape of `content/<set>/mythos.json`: the Mythos deck, one entry per card. */
@Serializable
data class MythosJson(
    val cards: List<MythosCardJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class MythosCardJson(
    val id: String,
    val name: String,
    /** A `MythosType` name. */
    val type: String,
    /** An `EnvironmentKind` name; environments only. */
    val environment: String? = null,
    val gateLocation: String,
    /** Required, except on a Rumor. */
    val clueLocation: String? = null,
    /** The street where a Rumor's activity happens; Rumors only. */
    val activityAt: String? = null,
    /** `DimensionSymbol` names in the black movement box. */
    val blackMoves: List<String> = emptyList(),
    /** `DimensionSymbol` names in the white movement box. */
    val whiteMoves: List<String> = emptyList(),
    val text: String = "",
)
