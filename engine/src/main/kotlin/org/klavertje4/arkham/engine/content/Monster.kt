package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.MonsterId

/**
 * The dimension symbols shared by monsters and gate markers. A Mythos card's
 * movement boxes list symbols; closing a gate returns the monsters with its
 * symbol to the cup.
 */
enum class DimensionSymbol { CIRCLE, CRESCENT, DIAMOND, HEXAGON, PLUS, SLASH, SQUARE, STAR, TRIANGLE }

/** How a monster moves in the Mythos phase, shown by its marker's border colour. */
enum class MovementType {
    /** Black border: one step along the matching arrow. */
    NORMAL,

    /** Yellow border: never moves. */
    STATIONARY,

    /** Red border: two steps, stopping on reaching an investigator. */
    FAST,

    /** Blue border: swoops on investigators in streets, otherwise waits in the Sky. */
    FLYING,

    /** Green border: follows the text on its marker. */
    UNIQUE,
}

/** The keyword abilities printed on a monster's combat side. */
enum class MonsterAbility {
    AMBUSH,
    ENDLESS,
    PHYSICAL_RESISTANCE,
    PHYSICAL_IMMUNITY,
    MAGICAL_RESISTANCE,
    MAGICAL_IMMUNITY,
    UNDEAD,
}

/** A printed check modifier and the damage dealt when the check fails. */
data class Rating(val modifier: Int, val damage: Int)

/**
 * A monster kind, as printed on both sides of its markers.
 *
 * @property count       how many markers of this kind the set has
 * @property awareness   modifier to Evade checks against it
 * @property horror      the Horror check, or null if it has none
 * @property combat      the Combat check modifier and damage
 * @property toughness   successes needed to defeat it
 * @property nightmarish Sanity lost even after defeating it
 * @property overwhelming Stamina lost even after defeating it
 * @property mask        only in the cup when the Ancient One calls for masks
 */
data class Monster(
    val id: MonsterId,
    val name: String,
    val count: Int,
    val dimension: DimensionSymbol,
    val movement: MovementType,
    val awareness: Int,
    val horror: Rating?,
    val combat: Rating,
    val toughness: Int,
    val abilities: Set<MonsterAbility>,
    val nightmarish: Int,
    val overwhelming: Int,
    val mask: Boolean,
    val text: String,
)
