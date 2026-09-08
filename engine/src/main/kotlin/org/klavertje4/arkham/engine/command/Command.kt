package org.klavertje4.arkham.engine.command

/**
 * A player intent, always tagged with the acting [seat].
 *
 * Commands are the only way the outside world mutates a game: `Engine.apply`
 * validates a command against
 * [org.klavertje4.arkham.engine.model.GameState.awaiting], emits
 * [org.klavertje4.arkham.engine.event.Event]s, and fast-forwards to the next
 * decision point.
 *
 * The full command set (`DeclareMovementPath`, `ChooseFightOrEvade`,
 * `SpendClueOnCheck`, `AttemptCloseGate`, …) lands alongside the phases that use
 * it. This skeleton defines only [EndPhaseAction].
 */
sealed interface Command {
    val seat: Int
}

/** The active investigator declares they are done acting in the current phase. */
data class EndPhaseAction(override val seat: Int) : Command
