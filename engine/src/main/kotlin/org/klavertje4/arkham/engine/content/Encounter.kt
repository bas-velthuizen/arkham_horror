package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GateCardId
import org.klavertje4.arkham.engine.model.LocationCardId
import org.klavertje4.arkham.engine.model.NeighborhoodId
import org.klavertje4.arkham.engine.model.OtherWorldId

/**
 * Amounts of the four investigator resources an effect gains, loses or costs.
 * Every amount is zero or more.
 */
data class Amounts(
    val money: Int = 0,
    val clues: Int = 0,
    val sanity: Int = 0,
    val stamina: Int = 0,
) {
    init {
        require(listOf(money, clues, sanity, stamina).all { it >= 0 }) { "amounts cannot be negative: $this" }
    }

    val isZero: Boolean get() = this == NONE

    companion object {
        val NONE = Amounts()
    }
}

/**
 * One step of an encounter, resolved in order by `rules.EffectFrame`: the data
 * vocabulary for encounter cards and location abilities
 * (`docs/02-architecture.md` §3.5). Effects that need item decks or combat
 * arrive with the build-order steps that add them.
 */
sealed interface Effect {

    /** A skill check; then [pass] or [fail] resolves before the effects after it. */
    data class Check(
        val kind: CheckKind,
        val modifier: Int,
        val difficulty: Int,
        val pass: List<Effect>,
        val fail: List<Effect>,
    ) : Effect

    /** The investigator picks one of [options]; only those they can pay for are offered. */
    data class Choose(val options: List<EffectOption>) : Effect

    /** Gain money and clue tokens; Sanity and Stamina up to their maximum. */
    data class Gain(val amounts: Amounts) : Effect

    /**
     * Lose resources, all at once. Money and clue tokens stop at zero; Sanity
     * or Stamina at zero brings a fate (insane, unconscious, lost or devoured).
     */
    data class Lose(val amounts: Amounts) : Effect

    /** Restore Sanity and/or Stamina to their maximum. */
    data class Restore(val sanity: Boolean, val stamina: Boolean) : Effect

    /** The investigator is delayed. */
    data object Delayed : Effect

    /** The investigator is lost in time and space. */
    data object LostInTimeAndSpace : Effect

    /** Other World only: return to Arkham at once, as at the end of exploring. */
    data object ReturnToArkham : Effect

    /** Arkham only: a gate (and a monster) appears at the encounter's location. */
    data object GateAppears : Effect

    /** Arkham only: move to the street of the encounter's location. */
    data object MoveToStreet : Effect

    /** The investigator becomes Blessed (a Curse is discarded instead). */
    data object Blessed : Effect

    /** The investigator becomes Cursed (a Blessing is discarded instead). */
    data object Cursed : Effect
}

/**
 * One choice in an [Effect.Choose] or a location ability.
 *
 * @property cost money and clue tokens paid on choosing it; offered only to an
 *                investigator who has them
 */
data class EffectOption(
    val label: String,
    val cost: Amounts = Amounts.NONE,
    val effects: List<Effect> = emptyList(),
)

/** One entry on an encounter card: the printed [text] and what it does. */
data class Encounter(
    val text: String,
    val effects: List<Effect>,
)

/**
 * A location-encounter card in a neighborhood's deck: one [Encounter] for each
 * location of the neighborhood.
 */
data class LocationCard(
    val id: LocationCardId,
    val neighborhood: NeighborhoodId,
    val encounters: Map<AreaId, Encounter>,
)

/**
 * A gate-encounter card: its [color] decides which Other Worlds it matches;
 * [encounters] has entries for some Other Worlds, and [other] is read in any
 * other matching world.
 */
data class GateCard(
    val id: GateCardId,
    val color: EncounterSymbol,
    val encounters: Map<OtherWorldId, Encounter>,
    val other: Encounter,
) {
    fun encounterIn(world: OtherWorldId): Encounter = encounters[world] ?: other
}

/**
 * A location's special ability, used instead of an encounter there (only while
 * it has no open gate): the investigator picks one of [options].
 */
data class LocationAbility(
    val location: AreaId,
    val name: String,
    val text: String,
    val options: List<EffectOption>,
)
