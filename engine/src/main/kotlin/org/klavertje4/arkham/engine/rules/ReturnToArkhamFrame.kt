package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.event.ExploredMarkerTaken
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason

/**
 * An investigator in an Other World returns to Arkham — at the end of
 * exploring (movement from the second area) or by an encounter: to a location
 * with an open gate to that world, choosing if there are several, taking an
 * explored marker. With no such gate they are lost in time and space. An
 * investigator no longer in an Other World (lost by an earlier effect) stays put.
 */
data class ReturnToArkhamFrame(val seat: Int) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        if (ctx.content.board.area(state.investigator(seat).position).otherWorld == null) return state.popWith(Done, ctx)
        val gates = gatesBack(state, ctx)
        return when (gates.size) {
            0 -> state.loseInTimeAndSpace(seat, ctx).popWith(Done, ctx)
            1 -> returnTo(state, gates.single(), ctx)
            else -> state.copy(awaiting = ChooseAreaPrompt(seat, ChooseAreaReason.RETURN_FROM_OTHER_WORLD, gates))
        }
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        if (cmd !is ChooseArea) throw IllegalCommandException("a return area is awaited, not ${cmd::class.simpleName}")
        if (cmd.area !in gatesBack(state, ctx)) throw IllegalCommandException("cannot return to '${cmd.area.value}'")
        return returnTo(state.copy(awaiting = null), cmd.area, ctx)
    }

    private fun gatesBack(state: GameState, ctx: RuleContext): Set<AreaId> {
        val world = ctx.content.board.area(state.investigator(seat).position).otherWorld ?: return emptySet()
        return state.board.gates.filterValues { ctx.content.gateMarker(it).otherWorld == world }.keys
    }

    private fun returnTo(state: GameState, location: AreaId, ctx: RuleContext): GameState {
        ctx.emit(InvestigatorMoved(seat, state.investigator(seat).position, location))
        ctx.emit(ExploredMarkerTaken(seat, location))
        return state
            .updateInvestigator(seat) { it.copy(position = location, explored = true) }
            .popWith(Done, ctx)
    }
}
