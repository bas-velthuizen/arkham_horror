package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.ChooseNewInvestigator
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.InvestigatorSetUp
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.ChooseNewInvestigatorPrompt

/**
 * One investigator's Upkeep (`docs/01-rules-and-entities.md` §3, Phase I).
 *
 * 1. The player of a **devoured** investigator picks a new one from those
 *    neither in play nor devoured, set up at home as at the start of the game,
 *    who places their sliders freely. With none left, the seat is out.
 * 2. An investigator Lost in Time and Space whose lost turn is over (no longer
 *    delayed) returns to any open Arkham location or street of their choice.
 * 3. They adjust their skill sliders up to Focus stops ([SliderFrame]).
 *
 * Refreshing exhausted cards and card upkeep actions (retainers, bank loans,
 * Blessing/Curse rolls) arrive with the card decks.
 */
data class UpkeepFrame(val seat: Int) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        if (investigator.devoured) {
            val spare = state.spareInvestigators(ctx)
            return if (spare.isEmpty()) state.popWith(Done, ctx) else state.copy(awaiting = ChooseNewInvestigatorPrompt(seat, spare))
        }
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

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState = when (cmd) {
        is ChooseArea -> {
            if (state.awaiting !is ChooseAreaPrompt || cmd.area !in returnChoices(state, ctx)) {
                throw IllegalCommandException("cannot return to '${cmd.area.value}'")
            }
            val from = state.investigator(seat).position
            ctx.emit(InvestigatorMoved(seat, from, cmd.area))
            state
                .copy(awaiting = null)
                .updateInvestigator(seat) { it.copy(position = cmd.area) }
        }
        is ChooseNewInvestigator -> {
            if (state.awaiting !is ChooseNewInvestigatorPrompt || cmd.investigator !in state.spareInvestigators(ctx)) {
                throw IllegalCommandException("cannot pick '${cmd.investigator.value}'")
            }
            val sheet = ctx.content.investigator(cmd.investigator)
            ctx.emit(InvestigatorSetUp(seat, sheet.id, sheet.home, sheet.money, sheet.clues))
            state
                .copy(awaiting = null)
                .updateInvestigator(seat) { startingState(sheet).copy(monsterTrophies = it.monsterTrophies, gateTrophies = it.gateTrophies) }
                .replaceTop(SliderFrame(seat, free = true))
        }
        else -> throw IllegalCommandException("${cmd::class.simpleName} does not answer ${state.awaiting}")
    }

    private fun returnChoices(state: GameState, ctx: RuleContext) =
        ctx.content.board.arkhamAreas.map { it.id }.filterNot { it in state.board.closed }.toSet()
}
