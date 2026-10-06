package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.Serializable

/**
 * JSON shape of `content/<set>/investigators.json`: one entry per investigator
 * sheet. [review] carries free-text notes on how the data was transcribed and
 * anything that still needs checking.
 */
@Serializable
data class InvestigatorsJson(
    val investigators: List<InvestigatorJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class InvestigatorJson(
    val id: String,
    val name: String,
    val occupation: String,
    val sanity: Int,
    val stamina: Int,
    val focus: Int,
    /** Id of the starting location. */
    val home: String,
    val money: Int,
    val clues: Int,
    val fixedItems: List<String> = emptyList(),
    /** Deck name (`COMMON`, `UNIQUE`, `SPELL`, `SKILL`, `ALLY`) → cards drawn. */
    val randomPossessions: Map<String, Int> = emptyMap(),
    val ability: AbilityJson,
    val noSetupClueAt: String? = null,
    val sliders: SlidersJson,
)

@Serializable
data class AbilityJson(
    val id: String,
    val name: String,
    val text: String,
)

/** Each track lists its four positions left to right as `[upper, lower]`. */
@Serializable
data class SlidersJson(
    val speedSneak: List<List<Int>>,
    val fightWill: List<List<Int>>,
    val loreLuck: List<List<Int>>,
)
