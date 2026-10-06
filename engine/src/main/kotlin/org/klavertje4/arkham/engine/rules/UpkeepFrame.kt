package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason

/**
 * One investigator's Upkeep (`docs/01-rules-and-entities.md` §3, Phase I).
 *
 * 1. An investigator Lost in Time and Space whose lost turn is over (no longer
 *    delayed) returns to any open Arkham location or street of their choice.
 * 2. They adjust their skill sliders up to Focus stops ([SliderFrame]).
 *
 * Refreshing exhausted cards and card upkeep actions (retainers, bank loans,
 * Blessing/Curse rolls) arrive with the card decks.
 */
data class UpkeepFrame(val seat: Int) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        return if (investigator.position == ctx.content.board.lostInTimeAndSpace && !investigator.delayed) {
            state.copy(
                awaiting = ChooseAreaPrompt(
                    seat,
                    ChooseAreaReason.RETURN_FROM_LOST_IN_TIME_AND_SPACE,
                    returnChoices(state, ctx),
                ),
            )
        } else {
            state.replaceTop(SliderFrame(seat, free = false))
        }
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        if (cmd !is ChooseArea) {
            throw IllegalCommandException("a return area is awaited, not ${cmd::class.simpleName}")
        }
        if (cmd.area !in returnChoices(state, ctx)) {
            throw IllegalCommandException("cannot return to '${cmd.area.value}'")
        }
        val from = state.investigator(seat).position
        ctx.emit(InvestigatorMoved(seat, from, cmd.area))
        return state
            .copy(awaiting = null)
            .updateInvestigator(seat) { it.copy(position = cmd.area) }
    }

    private fun returnChoices(state: GameState, ctx: RuleContext) =
        ctx.content.board.arkhamAreas.map { it.id }.filterNot { it in state.board.closed }.toSet()
}
