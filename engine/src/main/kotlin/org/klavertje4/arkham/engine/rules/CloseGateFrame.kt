package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.AttemptCloseGate
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.command.EndPhaseAction
import org.klavertje4.arkham.engine.command.SealWithClues
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.Skill
import org.klavertje4.arkham.engine.prompt.CloseGatePrompt
import org.klavertje4.arkham.engine.prompt.SealGatePrompt

/**
 * An investigator with an explored marker on an open gate
 * (`docs/01-rules-and-entities.md` §6):
 *
 * 1. they may attempt to close it with a Lore or Fight check, modified by the
 *    gate marker's close modifier; failing or declining changes nothing;
 * 2. having closed it ([closeGate]), with [CLUES_TO_SEAL] clue tokens they may
 *    seal it ([sealGate]);
 * 3. then victory is checked ([checkVictoryAfterClosing]).
 *
 * Sealing with an Elder Sign arrives with possessions (build-order step 12).
 *
 * @property sealing the gate is closed and the seal decision is pending
 */
data class CloseGateFrame(val seat: Int, val sealing: Boolean = false) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val location = state.investigator(seat).position
        val prompt = if (sealing) {
            SealGatePrompt(seat, location)
        } else {
            CloseGatePrompt(seat, location, closeModifier(state, ctx))
        }
        return state.copy(awaiting = prompt)
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val answered = state.copy(awaiting = null)
        return when {
            cmd is EndPhaseAction -> if (sealing) finish(answered, ctx) else answered.popWith(Done, ctx)
            cmd is AttemptCloseGate && !sealing -> {
                val kind = when (cmd.skill) {
                    Skill.LORE -> CheckKind.LORE
                    Skill.FIGHT -> CheckKind.FIGHT
                    else -> throw IllegalCommandException("a gate is closed with Lore or Fight, not ${cmd.skill}")
                }
                answered.push(CheckFrame(seat, kind, closeModifier(state, ctx)))
            }
            cmd is SealWithClues && sealing ->
                finish(answered.sealGate(seat, state.investigator(seat).position, ctx), ctx)
            else -> throw IllegalCommandException("${cmd::class.simpleName} does not answer ${state.awaiting}")
        }
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState {
        if (!(result as CheckResult).passed) return state.popWith(Done, ctx)
        val closed = state.closeGate(seat, state.investigator(seat).position, ctx)
        return if (closed.investigator(seat).clues >= CLUES_TO_SEAL) {
            closed.replaceTop(copy(sealing = true))
        } else {
            finish(closed, ctx)
        }
    }

    private fun finish(state: GameState, ctx: RuleContext): GameState =
        state.checkVictoryAfterClosing(ctx).popWith(Done, ctx)

    private fun closeModifier(state: GameState, ctx: RuleContext): Int =
        ctx.content.gateMarker(state.board.gates.getValue(state.investigator(seat).position)).closeModifier
}
