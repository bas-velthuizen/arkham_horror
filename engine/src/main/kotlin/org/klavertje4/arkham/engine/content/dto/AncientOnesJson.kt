package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.Serializable

/** JSON shape of `content/<set>/ancient-ones.json`. */
@Serializable
data class AncientOnesJson(
    val ancientOnes: List<AncientOneJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class AncientOneJson(
    val id: String,
    val name: String,
    val doomTrack: Int,
    val combatRating: Int,
    /** Whether mask monsters go in the monster cup (Nyarlathotep). */
    val maskMonsters: Boolean = false,
    val defenses: String = "",
    val worshippers: String = "",
    val power: String = "",
    val startOfBattle: String = "",
    val attack: String = "",
)
