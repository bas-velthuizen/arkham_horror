package org.klavertje4.arkham.engine.command

import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.Skill
import org.klavertje4.arkham.engine.model.SliderPositions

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
 * `SpendClueOnCheck`, `CastSpell`, …) lands alongside the phases that use
 * it.
 */
sealed interface Command {
    val seat: Int
}

/**
 * The active investigator declares they are done acting in the current phase.
 * Also declines a [org.klavertje4.arkham.engine.prompt.CloseGatePrompt] or
 * [org.klavertje4.arkham.engine.prompt.SealGatePrompt].
 */
data class EndPhaseAction(override val seat: Int) : Command

/** Spend one clue token on the current check to roll one extra die. */
data class SpendClue(override val seat: Int) : Command

/** Stop spending clue tokens and resolve the current check. */
data class StopSpendingClues(override val seat: Int) : Command

/**
 * Place the three skill sliders. Freely during setup; in Upkeep the total stops
 * moved may not exceed the investigator's Focus. Submitting the current
 * positions keeps them.
 */
data class SetSliders(
    override val seat: Int,
    val sliders: SliderPositions,
) : Command

/** Move one step to an adjacent Arkham area, spending one movement point. */
data class MoveTo(override val seat: Int, val area: AreaId) : Command

/** Stop moving for this phase; clue tokens here are picked up. */
data class EndMovement(override val seat: Int) : Command

/** Pick one of the areas offered by a [org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt]. */
data class ChooseArea(override val seat: Int, val area: AreaId) : Command

/** Pick one investigator (by [target] seat) offered by a [org.klavertje4.arkham.engine.prompt.ChooseInvestigatorPrompt]. */
data class ChooseInvestigator(override val seat: Int, val target: Int) : Command

/** Pick nobody, where a [org.klavertje4.arkham.engine.prompt.ChooseInvestigatorPrompt] allows it (`mayDecline`). */
data class ChooseNoInvestigator(override val seat: Int) : Command

/** Pick the option at [option] (0-based) offered by a [org.klavertje4.arkham.engine.prompt.ChooseOptionPrompt]. */
data class ChooseOption(override val seat: Int, val option: Int) : Command

/** Replace a devoured investigator with [investigator], offered by a [org.klavertje4.arkham.engine.prompt.ChooseNewInvestigatorPrompt]. */
data class ChooseNewInvestigator(override val seat: Int, val investigator: InvestigatorId) : Command

/** Fight the monster offered by a [org.klavertje4.arkham.engine.prompt.FightOrEvadePrompt]: a Combat check. */
data class Fight(override val seat: Int) : Command

/** Evade (or, in combat, flee) the monster offered by a [org.klavertje4.arkham.engine.prompt.FightOrEvadePrompt]: an Evade check. */
data class Evade(override val seat: Int) : Command

/** Try to close the gate offered by a [org.klavertje4.arkham.engine.prompt.CloseGatePrompt] with [skill]: Lore or Fight. */
data class AttemptCloseGate(override val seat: Int, val skill: Skill) : Command

/** Spend clue tokens to seal the gate offered by a [org.klavertje4.arkham.engine.prompt.SealGatePrompt]. */
data class SealWithClues(override val seat: Int) : Command
