package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.command.EndMovement
import org.klavertje4.arkham.engine.command.MoveTo
import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.event.CluesPickedUp
import org.klavertje4.arkham.engine.event.DelayEnded
import org.klavertje4.arkham.engine.event.ExploredMarkerTaken
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.LostInTimeAndSpace
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.MovePrompt

/**
 * One investigator's Movement (`docs/01-rules-and-entities.md` §3, Phase II).
 *
 * - **Delayed**: stands back up instead of moving.
 * - **Arkham**: gets movement points equal to Speed and moves **one step at a
 *   time** ([MoveTo], 1 point each) until they [EndMovement] or run out of
 *   points; then picks up any clue tokens where they stopped. Leaving an area
 *   loses the explored marker. Monsters interrupting movement arrive in step 4.
 * - **Other World area 1**: moves to area 2.
 * - **Other World area 2**: returns to a location with an open gate to that
 *   world (choosing if there are several) and takes an explored marker; with no
 *   such gate, is Lost in Time and Space (and delayed).
 * - **Lost in Time and Space**: does nothing (returns in Upkeep).
 *
 * @property pointsLeft movement points remaining, or null until Arkham
 *                      movement starts
 */
data class MovementFrame(
    val seat: Int,
    val pointsLeft: Int? = null,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        if (investigator.delayed) {
            ctx.emit(DelayEnded(seat))
            return state.updateInvestigator(seat) { it.copy(delayed = false) }.popWith(Done, ctx)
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
                ctx.emit(InvestigatorMoved(seat, prompt.position, cmd.area))
                state
                    .copy(awaiting = null)
                    .updateInvestigator(seat) { it.copy(position = cmd.area, explored = false) }
                    .replaceTop(copy(pointsLeft = prompt.pointsLeft - 1))
            }
            cmd is EndMovement && prompt is MovePrompt -> endMovement(state.copy(awaiting = null), ctx)
            cmd is ChooseArea && prompt is ChooseAreaPrompt -> {
                if (cmd.area !in prompt.choices) {
                    throw IllegalCommandException("cannot return to '${cmd.area.value}'")
                }
                returnTo(state.copy(awaiting = null), cmd.area, ctx)
            }
            else -> throw IllegalCommandException("${cmd::class.simpleName} does not answer $prompt")
        }
    }

    private fun arkhamStep(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        val points = pointsLeft ?: investigator.skills.speed
        if (points == 0) return endMovement(state, ctx)
        // Arkham areas only connect to each other, so every neighbor is in Arkham.
        val board = ctx.content.board
        val reachable = board.neighbors(investigator.position).filterNot { board.area(it).closed }.toSet()
        return state
            .replaceTop(copy(pointsLeft = points))
            .copy(awaiting = MovePrompt(seat, investigator.position, points, reachable))
    }

    private fun endMovement(state: GameState, ctx: RuleContext): GameState {
        val position = state.investigator(seat).position
        val clues = state.board.cluesAt(position)
        if (clues == 0) return state.popWith(Done, ctx)
        ctx.emit(CluesPickedUp(seat, position, clues))
        return state
            .copy(board = state.board.withClues(position, 0))
            .updateInvestigator(seat) { it.copy(clues = it.clues + clues) }
            .popWith(Done, ctx)
    }

    private fun otherWorldStep(state: GameState, ctx: RuleContext): GameState {
        val position = state.investigator(seat).position
        val board = ctx.content.board
        val world = board.otherWorld(checkNotNull(board.area(position).otherWorld))

        if (position == world.area1) {
            ctx.emit(InvestigatorMoved(seat, position, world.area2))
            return state.updateInvestigator(seat) { it.copy(position = world.area2) }.popWith(Done, ctx)
        }

        val gates = state.board.openGates.filterValues { it == world.id }.keys
        return when (gates.size) {
            0 -> {
                val lost = board.lostInTimeAndSpace
                ctx.emit(InvestigatorMoved(seat, position, lost))
                ctx.emit(LostInTimeAndSpace(seat))
                state.updateInvestigator(seat) { it.copy(position = lost, delayed = true) }.popWith(Done, ctx)
            }
            1 -> returnTo(state, gates.single(), ctx)
            else -> state.copy(
                awaiting = ChooseAreaPrompt(seat, ChooseAreaReason.RETURN_FROM_OTHER_WORLD, gates),
            )
        }
    }

    private fun returnTo(state: GameState, location: AreaId, ctx: RuleContext): GameState {
        val from = state.investigator(seat).position
        ctx.emit(InvestigatorMoved(seat, from, location))
        ctx.emit(ExploredMarkerTaken(seat, location))
        return state
            .updateInvestigator(seat) { it.copy(position = location, explored = true) }
            .popWith(Done, ctx)
    }
}
