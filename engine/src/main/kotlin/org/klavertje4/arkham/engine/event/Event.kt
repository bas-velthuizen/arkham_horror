package org.klavertje4.arkham.engine.event

import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase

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
 * A clue token was spent on the current check for one extra [die].
 * [successes] is the check's running total afterwards.
 */
data class ClueSpentOnCheck(
    val seat: Int,
    val die: Int,
    val successes: Int,
) : Event

/** A skill check finished: [passed] iff `successes >= difficulty`. */
data class CheckResolved(
    val seat: Int,
    val kind: CheckKind,
    val successes: Int,
    val passed: Boolean,
) : Event

/** A victory or defeat condition was met; the game is over. */
data class GameEnded(val outcome: Outcome) : Event
