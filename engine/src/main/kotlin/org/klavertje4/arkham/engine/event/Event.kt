package org.klavertje4.arkham.engine.event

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
 * Only the turn-structure events exist in this skeleton; rule events
 * (`GateOpened`, `CheckRolled`, `MonsterMoved`, …) arrive with their phases.
 */
sealed interface Event

/** Emitted once by `Engine.newGame`. */
data class GameStarted(val seed: Long, val seatCount: Int) : Event

/** The turn advanced from one phase to the next (or wrapped to a new turn). */
data class PhaseAdvanced(val from: Phase, val to: Phase, val turn: Int) : Event

/** The First Player marker passed one seat to the left at end of turn. */
data class FirstPlayerPassed(val newFirstPlayerSeat: Int) : Event

/** A victory or defeat condition was met; the game is over. */
data class GameEnded(val outcome: Outcome) : Event
