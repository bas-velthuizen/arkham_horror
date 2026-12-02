package org.klavertje4.arkham.engine.event

import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.AwakenReason
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GateCardId
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.LocationCardId
import org.klavertje4.arkham.engine.model.MonsterId
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.OtherWorldId
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SliderPositions

/**
 * An immutable fact about something that happened in a game.
 *
 * The event log is the source of truth (`docs/02-architecture.md` §1): game
 * state is a fold over events. Events carry **already-resolved** values — dice
 * that were rolled, the card that was drawn — so replaying the log never touches
 * the RNG and is bit-for-bit deterministic.
 *
 * Rule events (`GateOpened`, `MonsterMoved`, …) arrive with the build-order
 * steps that implement them.
 */
sealed interface Event

/** Emitted once by `Engine.newGame`. */
data class GameStarted(val seed: Long, val seatCount: Int) : Event

/** The turn advanced from one phase to the next (or wrapped to a new turn). */
data class PhaseAdvanced(val from: Phase, val to: Phase, val turn: Int) : Event

/** The First Player marker passed one seat to the left at end of turn. */
data class FirstPlayerPassed(val newFirstPlayerSeat: Int) : Event

/**
 * The initial roll of a skill check. [dice] has `max(0, skill + modifier)`
 * entries; [successes] counts those at or above the investigator's success
 * threshold (5, or 4 if Blessed, 6 if Cursed).
 */
data class CheckRolled(
    val seat: Int,
    val kind: CheckKind,
    val modifier: Int,
    val difficulty: Int,
    val dice: List<Int>,
    val successes: Int,
) : Event

/**
 * A clue token was spent on the current check, rolling [dice] (one die, or two
 * with Joe Diamond's Hunches). [successes] is the check's running total
 * afterwards.
 */
data class ClueSpentOnCheck(
    val seat: Int,
    val dice: List<Int>,
    val successes: Int,
) : Event

/** A skill check finished: [passed] iff `successes >= difficulty`. */
data class CheckResolved(
    val seat: Int,
    val kind: CheckKind,
    val successes: Int,
    val passed: Boolean,
) : Event

/** Setup placed an investigator at their home with their starting resources. */
data class InvestigatorSetUp(
    val seat: Int,
    val investigator: InvestigatorId,
    val home: AreaId,
    val money: Int,
    val clues: Int,
) : Event

/** A clue token was placed on a location (setup, or a Mythos card). */
data class ClueTokenPlaced(val area: AreaId) : Event

/** An investigator placed their skill sliders. */
data class SlidersSet(val seat: Int, val sliders: SliderPositions) : Event

/** An investigator moved (one step in Arkham, or between Other World areas, or back to Arkham). */
data class InvestigatorMoved(val seat: Int, val from: AreaId, val to: AreaId) : Event

/** An investigator ended their movement and picked up the clue tokens there. */
data class CluesPickedUp(val seat: Int, val area: AreaId, val count: Int) : Event

/** A delayed investigator stood back up instead of moving. */
data class DelayEnded(val seat: Int) : Event

/** An investigator returned from an Other World and took an explored marker. */
data class ExploredMarkerTaken(val seat: Int, val area: AreaId) : Event

/** An investigator was lost in time and space (and delayed). */
data class LostInTimeAndSpace(val seat: Int) : Event

/** The first player drew a Mythos card. */
data class MythosCardDrawn(val card: MythosCardId) : Event

/** The Mythos draw pile ran out and the discard pile was shuffled into it. */
data class MythosDeckReshuffled(val cards: Int) : Event

/** A Mythos card was discarded without its ability (a Rumor at setup, or a second Rumor). */
data class MythosCardDiscarded(val card: MythosCardId) : Event

/** Why a Mythos card's gate did not open. */
enum class GateBlocked {
    /** The location is sealed by an elder sign. */
    ELDER_SIGN,

    /** Kate Winthrop's Science!: gates cannot appear in her location. */
    SCIENCE,
}

/** A Mythos card's gate location could not get a gate; nothing happened there. */
data class NoGateOpened(val area: AreaId, val reason: GateBlocked) : Event

/** A doom token was added to the doom track, which now holds [doom] of [track]. */
data class DoomAdvanced(val doom: Int, val track: Int) : Event

/** A gate opened on [area], leading to [otherWorld]. */
data class GateOpened(val area: AreaId, val gate: GateMarkerId, val otherWorld: OtherWorldId) : Event

/** Clue tokens on a location were discarded because a gate opened there. */
data class CluesDiscarded(val area: AreaId, val count: Int) : Event

/**
 * An investigator was drawn through a gate to the Other World's first area:
 * [delayed] when the gate opened on them, not when they entered an open gate
 * in the Arkham Encounters phase.
 */
data class DrawnThroughGate(val seat: Int, val from: AreaId, val to: AreaId, val delayed: Boolean = true) : Event

/** A gate opened where one already was: [monsters] monsters pour out of the open gates. */
data class MonsterSurge(val area: AreaId, val monsters: Int) : Event

/** A monster was drawn from the cup and placed in [area] (possibly the Outskirts). */
data class MonsterAppeared(val marker: MonsterMarkerId, val monster: MonsterId, val area: AreaId) : Event

/** The Outskirts overflowed: [markers] all went back to the cup. */
data class OutskirtsCleared(val markers: List<MonsterMarkerId>) : Event

/** The terror level rose to [level]. */
data class TerrorRose(val level: Int) : Event

/** A location closed; anyone in it was moved to the street. */
data class LocationClosed(val area: AreaId) : Event

/** A monster moved from one area to another. */
data class MonsterMoved(val marker: MonsterMarkerId, val from: AreaId, val to: AreaId) : Event

/** Monsters were returned to the cup by a card effect or a closed gate. */
data class MonstersReturnedToCup(val markers: List<MonsterMarkerId>) : Event

/** A unique monster rolled a die for its movement (the Chthonian). */
data class MonsterDieRolled(val marker: MonsterMarkerId, val die: Int) : Event

/** An investigator gained resources: the amounts actually gained (Sanity and Stamina stop at their maximum). */
data class ResourcesGained(val seat: Int, val money: Int, val clues: Int, val sanity: Int, val stamina: Int) : Event

/** An investigator lost resources: the amounts actually lost (nothing goes below zero). */
data class ResourcesLost(val seat: Int, val money: Int, val clues: Int, val sanity: Int, val stamina: Int) : Event

/** An investigator was delayed. */
data class InvestigatorDelayed(val seat: Int) : Event

/** An investigator became Blessed or Cursed, or lost both when the two met ([Blessing.NONE]). */
data class BlessingChanged(val seat: Int, val blessing: Blessing) : Event

/** What happens to an investigator whose Sanity or Stamina reaches zero. */
enum class Fate {
    /** 0 Sanity in Arkham: to Arkham Asylum with 1 Sanity. */
    INSANE,

    /** 0 Stamina in Arkham: to St. Mary's Hospital with 1 Stamina. */
    UNCONSCIOUS,

    /** 0 Sanity or Stamina outside Arkham: lost in time and space, delayed, with at least 1 of each. */
    LOST_IN_TIME_AND_SPACE,

    /** Both at 0 at once: out of play, every possession and clue discarded. */
    DEVOURED,
}

/** The investigator in [seat] evaded [marker], or fled from it in combat. */
data class MonsterEvaded(val seat: Int, val marker: MonsterMarkerId) : Event

/** The investigator in [seat] is in combat with [marker]. */
data class CombatStarted(val seat: Int, val marker: MonsterMarkerId) : Event

/**
 * The investigator in [seat] defeated [marker]: taken as a monster trophy, or
 * back to the cup if it is Endless ([trophy] false).
 */
data class MonsterDefeated(val seat: Int, val marker: MonsterMarkerId, val trophy: Boolean) : Event

/**
 * An investigator met a [fate], discarding [cluesDiscarded] clue tokens (half,
 * rounded down; all if devoured) and ending up in [to] (unchanged if devoured).
 */
data class InvestigatorFateMet(val seat: Int, val fate: Fate, val cluesDiscarded: Int, val to: AreaId) : Event

/** An investigator at a location drew [card] from the neighborhood's deck (shuffled first). */
data class LocationEncounterDrawn(val seat: Int, val location: AreaId, val card: LocationCardId) : Event

/** An investigator used [location]'s special ability instead of an encounter, choosing [option]. */
data class LocationAbilityUsed(val seat: Int, val location: AreaId, val option: String) : Event

/**
 * An investigator in an Other World drew [card] from the gate deck. Cards that
 * don't [match] the world's encounter symbols go to the bottom and the next is
 * drawn; the matching one is resolved, then goes to the bottom too.
 */
data class GateCardDrawn(val seat: Int, val card: GateCardId, val match: Boolean) : Event

/** An investigator picked [option] in an encounter's choice. */
data class OptionChosen(val seat: Int, val option: String) : Event

/** A Headline's ability resolved; the card was discarded. */
data class HeadlineResolved(val card: MythosCardId) : Event

/** An Environment came into play, replacing [replaced] (discarded) if there was one. */
data class EnvironmentEnteredPlay(val card: MythosCardId, val replaced: MythosCardId?) : Event

/** A Rumor came into play. */
data class RumorEnteredPlay(val card: MythosCardId) : Event

/**
 * The Ancient One awoke: the doom track is filled to [doom] and the final
 * battle begins.
 */
data class AncientOneAwakened(val ancientOne: AncientOneId, val reason: AwakenReason, val doom: Int) : Event

/** Round [round] of the final battle begins. */
data class FinalBattleRoundStarted(val round: Int) : Event

/** The investigators knocked a doom token off the Ancient One, leaving [doom] of [track]. */
data class DoomRemoved(val doom: Int, val track: Int) : Event

/** A victory or defeat condition was met; the game is over. */
data class GameEnded(val outcome: Outcome) : Event

/** The investigator in [seat] closed the gate on [area], taking [gate] as a trophy. */
data class GateClosed(val seat: Int, val area: AreaId, val gate: GateMarkerId) : Event

/** The investigator in [seat] sealed [area] with an elder sign. */
data class GateSealed(val seat: Int, val area: AreaId) : Event
