package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.Serializable

/**
 * JSON shape of `content/<set>/monsters.json`: one entry per monster kind, with
 * how many markers of it the set has. [review] carries notes on how the data
 * was transcribed and anything that still needs checking.
 */
@Serializable
data class MonstersJson(
    val monsters: List<MonsterJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class MonsterJson(
    val id: String,
    val name: String,
    val count: Int,
    /** A `DimensionSymbol` name. */
    val dimension: String,
    /** A `MovementType` name. */
    val movement: String,
    val awareness: Int,
    /** Null for a monster with no Horror check (printed '-'). */
    val horror: RatingJson?,
    val combat: RatingJson,
    val toughness: Int,
    /** `MonsterAbility` names. */
    val abilities: List<String> = emptyList(),
    val nightmarish: Int = 0,
    val overwhelming: Int = 0,
    /** Mask monsters only go in the cup for Nyarlathotep. */
    val mask: Boolean = false,
    val text: String = "",
)

/** A printed modifier and the damage dealt on a failed check. */
@Serializable
data class RatingJson(
    val rating: Int,
    val damage: Int,
)
