package org.klavertje4.arkham.engine.prompt

import org.klavertje4.arkham.engine.model.CheckKind

/**
 * What player input the engine is currently blocked on.
 *
 * When [org.klavertje4.arkham.engine.model.GameState.awaiting] is non-null the
 * engine cannot auto-advance: exactly one seat must submit a matching
 * [org.klavertje4.arkham.engine.command.Command]. When it is null, `Engine.run`
 * fast-forwards through automatic steps until the next decision point or the
 * end of the game.
 *
 * Every concrete prompt carries:
 * - [seat] — who must decide (usually the active investigator, sometimes the
 *   first player for shared choices like clue-token assignment);
 * - a discriminated type (the subclass), and
 * - the **legal option space** for that decision, so the client can render the
 *   affordance without re-deriving the rules (e.g. the reachable areas for a
 *   movement prompt, the monster and whether fleeing is allowed for a
 *   fight-or-evade prompt).
 *
 * Prompts are raised by the top frame of the resolution stack
 * ([org.klavertje4.arkham.engine.rules.Frame]).
 */
sealed interface PendingPrompt {
    val seat: Int
}

/**
 * The skill-check dialog: after the roll, the investigator may spend clue tokens
 * one at a time for an extra die each. Answered by
 * [org.klavertje4.arkham.engine.command.SpendClue] or
 * [org.klavertje4.arkham.engine.command.StopSpendingClues].
 *
 * Raised only while spending can help — the check is still failing — unless the
 * check counts extra successes (final battle), and only while the investigator
 * has clues.
 *
 * @property dice           every die rolled so far, including clue dice
 * @property successes      successes so far
 * @property difficulty     successes needed to pass
 * @property cluesAvailable clue tokens the investigator holds (≥ 1)
 */
data class SpendCluePrompt(
    override val seat: Int,
    val kind: CheckKind,
    val dice: List<Int>,
    val successes: Int,
    val difficulty: Int,
    val cluesAvailable: Int,
) : PendingPrompt
