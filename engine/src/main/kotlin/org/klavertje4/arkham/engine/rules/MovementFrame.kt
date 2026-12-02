package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.command.EndMovement
import org.klavertje4.arkham.engine.command.MoveTo
import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.event.DelayEnded
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.MovePrompt

/**
 * One investigator's Movement (`docs/01-rules-and-entities.md` §3, Phase II).
 *
 * - **Delayed**: stands back up instead of moving, but still evades or fights
 *   each monster in their area.
 * - **Arkham**: gets movement points equal to Speed (1 less under Icy
 *   Conditions) and moves **one step at a
 *   time** ([MoveTo], 1 point each) until they [EndMovement] or run out of
 *   points; then picks up any clue tokens where they stopped. Leaving an area
 *   loses the explored marker; closed locations can't be entered.
 * - **Monsters** ([MeetMonstersFrame]): leaving an area, or ending movement in
 *   one, means evading or fighting each monster there. Any combat (including a
 *   failed evade) ends movement where the investigator is.
 * - **Other World area 1**: moves to area 2.
 * - **Other World area 2**: returns to Arkham ([ReturnToArkhamFrame]).
 * - **Lost in Time and Space**: does nothing (returns in Upkeep).
 *
 * @property pointsLeft movement points remaining, or null until Arkham
 *                      movement starts
 * @property leavingTo  the area to move on to once the monsters here are
 *                      evaded; null while ending movement among monsters
 */
data class MovementFrame(
    val seat: Int,
    val pointsLeft: Int? = null,
    val leavingTo: AreaId? = null,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        if (investigator.delayed) {
            ctx.emit(DelayEnded(seat))
            val up = state.updateInvestigator(seat) { it.copy(delayed = false) }
            // No movement, so no clues; but monsters where they stand are still met.
            return if (up.board.monstersIn(investigator.position).isEmpty()) {
                up.popWith(Done, ctx)
            } else {
                up.replaceTop(MeetMonstersFrame(seat, investigator.position))
            }
        }
        val area = ctx.content.board.area(investigator.position)
        return when (area.kind) {
            AreaKind.LOCATION, AreaKind.STREET -> arkhamStep(state, ctx)
            AreaKind.OTHER_WORLD -> otherWorldStep(state, ctx)
            else -> state.popWith(Done, ctx)
        }
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val prompt = state.awaiting
        return when {
            cmd is MoveTo && prompt is MovePrompt -> {
                if (cmd.area !in prompt.reachable) {
                    throw IllegalCommandException("'${cmd.area.value}' is not reachable from '${prompt.position.value}'")
                }
                val answered = state.copy(awaiting = null)
                if (state.board.monstersIn(prompt.position).isEmpty()) {
                    move(answered, cmd.area, ctx)
                } else {
                    answered.replaceTop(copy(leavingTo = cmd.area)).push(MeetMonstersFrame(seat, prompt.position))
                }
            }
            cmd is EndMovement && prompt is MovePrompt -> endMovement(state.copy(awaiting = null), ctx)
            else -> throw IllegalCommandException("${cmd::class.simpleName} does not answer $prompt")
        }
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState {
        val to = leavingTo
        return if (to != null && (result as MonstersMet).evadedAll) move(state, to, ctx) else finish(state, ctx)
    }

    private fun move(state: GameState, to: AreaId, ctx: RuleContext): GameState {
        ctx.emit(InvestigatorMoved(seat, state.investigator(seat).position, to))
        return state
            .updateInvestigator(seat) { it.copy(position = to, explored = false) }
            .replaceTop(copy(pointsLeft = checkNotNull(pointsLeft) - 1, leavingTo = null))
    }

    private fun arkhamStep(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        val points = pointsLeft ?: MythosAbilities.movementPoints(state, investigator.skills.speed)
        if (points == 0) return endMovement(state, ctx)
        // Arkham areas only connect to each other, so every neighbor is in Arkham.
        val reachable = ctx.content.board.neighbors(investigator.position).filterNot { it in state.board.closed }.toSet()
        return state
            .replaceTop(copy(pointsLeft = points))
            .copy(awaiting = MovePrompt(seat, investigator.position, points, reachable))
    }

    private fun endMovement(state: GameState, ctx: RuleContext): GameState {
        val position = state.investigator(seat).position
        if (state.board.monstersIn(position).isEmpty()) return finish(state, ctx)
        return state.replaceTop(copy(leavingTo = null)).push(MeetMonstersFrame(seat, position))
    }

    /** Movement is over: clue tokens where the investigator stands are picked up. */
    private fun finish(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        val picked = if (investigator.devoured) state else state.pickUpClues(seat, investigator.position, ctx)
        return picked.popWith(Done, ctx)
    }

    private fun otherWorldStep(state: GameState, ctx: RuleContext): GameState {
        val position = state.investigator(seat).position
        val board = ctx.content.board
        val world = board.otherWorld(checkNotNull(board.area(position).otherWorld))

        if (position == world.area1) {
            ctx.emit(InvestigatorMoved(seat, position, world.area2))
            return state.updateInvestigator(seat) { it.copy(position = world.area2) }.popWith(Done, ctx)
        }
        return state.replaceTop(ReturnToArkhamFrame(seat))
    }
}
