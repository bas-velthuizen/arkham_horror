package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.command.SpendClue
import org.klavertje4.arkham.engine.command.StopSpendingClues
import org.klavertje4.arkham.engine.event.CheckResolved
import org.klavertje4.arkham.engine.event.CheckRolled
import org.klavertje4.arkham.engine.event.ClueSpentOnCheck
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.rollDice
import org.klavertje4.arkham.engine.model.rollDie
import org.klavertje4.arkham.engine.prompt.SpendCluePrompt
import kotlin.math.max

/**
 * A skill check in progress (`docs/01-rules-and-entities.md` §4–5).
 *
 * 1. **Roll** `max(0, skill + modifier)` dice; each die at or above the
 *    investigator's success threshold (5, Blessed 4, Cursed 6) is a success.
 *    Zero dice means no initial successes, but clues may still be spent.
 * 2. **Spend clues**, one at a time, each rolling one extra die. The engine
 *    prompts with [SpendCluePrompt] only while the investigator has clues and
 *    the check is still failing — or always, if [offerCluesWhenPassed] is set
 *    for checks where extra successes count (the final battle).
 * 3. **Resolve**: pass iff `successes >= difficulty`. Pops with a
 *    [CheckResult] for the rule that pushed this frame.
 *
 * @property modifier   the sum of all modifiers, including bonuses that apply
 *                      only to a special check ([CheckKind.EVADE], …)
 * @property difficulty successes needed to pass (≥ 1)
 * @property dice       every die rolled so far, or null until the initial roll
 * @property successes  successes so far
 */
data class CheckFrame(
    val seat: Int,
    val kind: CheckKind,
    val modifier: Int = 0,
    val difficulty: Int = 1,
    val offerCluesWhenPassed: Boolean = false,
    val dice: List<Int>? = null,
    val successes: Int = 0,
) : Frame {
    init {
        require(difficulty >= 1) { "difficulty must be at least 1, was $difficulty" }
    }

    val passed: Boolean get() = successes >= difficulty

    override fun step(state: GameState, sink: MutableList<Event>): GameState {
        val investigator = state.investigator(seat)

        if (dice == null) {
            val pool = max(0, investigator.skills[kind.baseSkill] + modifier)
            val (rolled, rng) = state.rng.rollDice(pool)
            val rolledSuccesses = rolled.count(investigator.blessing::isSuccess)
            sink += CheckRolled(seat, kind, modifier, difficulty, rolled, rolledSuccesses)
            return state.copy(rng = rng).replaceTop(copy(dice = rolled, successes = rolledSuccesses))
        }

        val spendingCanHelp = !passed || offerCluesWhenPassed
        return if (investigator.clues > 0 && spendingCanHelp) {
            state.copy(
                awaiting = SpendCluePrompt(seat, kind, dice, successes, difficulty, investigator.clues),
            )
        } else {
            resolve(state, sink)
        }
    }

    override fun apply(state: GameState, cmd: Command, sink: MutableList<Event>): GameState =
        when (cmd) {
            is SpendClue -> spendClue(state, sink)
            is StopSpendingClues -> resolve(state.copy(awaiting = null), sink)
            else -> throw IllegalCommandException(
                "a skill check awaits SpendClue or StopSpendingClues, not ${cmd::class.simpleName}",
            )
        }

    private fun spendClue(state: GameState, sink: MutableList<Event>): GameState {
        val rolledSoFar = checkNotNull(dice) { "cannot spend a clue before the initial roll" }
        val investigator = state.investigator(seat)
        val (die, rng) = state.rng.rollDie()
        val total = successes + if (investigator.blessing.isSuccess(die)) 1 else 0
        sink += ClueSpentOnCheck(seat, die, total)
        return state
            .copy(rng = rng, awaiting = null)
            .updateInvestigator(seat) { it.copy(clues = it.clues - 1) }
            .replaceTop(copy(dice = rolledSoFar + die, successes = total))
    }

    private fun resolve(state: GameState, sink: MutableList<Event>): GameState {
        sink += CheckResolved(seat, kind, successes, passed)
        return state.popWith(CheckResult(seat, kind, successes, passed), sink)
    }
}
