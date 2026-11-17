package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.content.DimensionSymbol
import org.klavertje4.arkham.engine.content.MovementArrow
import org.klavertje4.arkham.engine.content.MovementType
import org.klavertje4.arkham.engine.event.MonsterMoved
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason

/**
 * Moves the monsters whose dimension symbol is in one of the drawn Mythos
 * card's movement boxes (`docs/01-rules-and-entities.md` §3, Phase V step 3),
 * one monster at a time in marker order:
 *
 * - a monster sharing its area with an investigator stays put;
 * - **normal**: one step along the arrow of its box's colour;
 * - **fast**: two steps, stopping early on reaching an investigator (one step
 *   while Icy Conditions is in play);
 * - **stationary**: never moves;
 * - **flying**: swoops into an adjacent street holding an investigator (from the
 *   Sky: any such street), preferring the lowest Sneak; with none, flies up to
 *   the Sky (or stays there);
 * - **unique**: follows its own rule ([UniqueMovement]).
 *
 * Where the rules leave a tie, the first player picks the destination.
 *
 * @property queue    monsters still to move, or null until the frame starts
 * @property choosing the monster whose destination the first player is picking
 */
data class MonsterMovementFrame(
    val black: Set<DimensionSymbol>,
    val white: Set<DimensionSymbol>,
    val queue: List<MonsterMarkerId>? = null,
    val choosing: MonsterMarkerId? = null,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val pending = queue ?: return state.replaceTop(copy(queue = listed(state, ctx)))
        val marker = pending.firstOrNull() ?: return state.popWith(Done, ctx)
        val next = copy(queue = pending.drop(1))
        return when (val move = move(state.replaceTop(next), marker, ctx)) {
            is MonsterMove.Moved -> move.state
            is MonsterMove.Choose -> move.state
                .replaceTop(next.copy(choosing = marker))
                .copy(awaiting = ChooseAreaPrompt(move.state.firstPlayerSeat, ChooseAreaReason.MONSTER_DESTINATION, move.choices))
        }
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val prompt = state.awaiting
        val marker = choosing
        if (cmd !is ChooseArea || prompt !is ChooseAreaPrompt || marker == null) {
            throw IllegalCommandException("${cmd::class.simpleName} does not answer $prompt")
        }
        if (cmd.area !in prompt.choices) throw IllegalCommandException("the monster cannot move to '${cmd.area.value}'")
        return state.copy(awaiting = null).replaceTop(copy(choosing = null)).moveMonsterTo(marker, cmd.area, ctx)
    }

    /** Monsters on the board (Arkham and the Sky, not the Outskirts) whose symbol is listed. */
    private fun listed(state: GameState, ctx: RuleContext): List<MonsterMarkerId> {
        val symbols = black + white
        return state.board.monsters
            .filter { (marker, area) -> area != ctx.content.board.outskirts && ctx.content.monster(marker).dimension in symbols }
            .keys.sortedBy { it.value }
    }

    private fun move(state: GameState, marker: MonsterMarkerId, ctx: RuleContext): MonsterMove {
        val position = state.board.monsters[marker] ?: return MonsterMove.Moved(state) // returned to the cup meanwhile
        if (state.seatsAt(position).isNotEmpty()) return MonsterMove.Moved(state)
        val monster = ctx.content.monster(marker)
        val arrow = if (monster.dimension in black) MovementArrow.BLACK else MovementArrow.WHITE
        return when (MythosAbilities.movementType(state, monster)) {
            MovementType.STATIONARY -> MonsterMove.Moved(state)
            MovementType.NORMAL -> MonsterMove.Moved(state.followArrows(marker, position, arrow, steps = 1, ctx))
            MovementType.FAST -> MonsterMove.Moved(state.followArrows(marker, position, arrow, steps = 2, ctx))
            MovementType.FLYING -> fly(state, marker, position, ctx)
            MovementType.UNIQUE -> UniqueMovement.handlers[monster.id]?.invoke(state, marker, ctx) ?: MonsterMove.Moved(state)
        }
    }

    private fun GameState.followArrows(
        marker: MonsterMarkerId,
        from: AreaId,
        arrow: MovementArrow,
        steps: Int,
        ctx: RuleContext,
    ): GameState {
        var s = this
        var at = from
        repeat(steps) {
            val to = ctx.content.board.monsterMoveTargets(at, arrow).singleOrNull() ?: return s
            if (to in s.board.closed) return s
            s = s.moveMonsterTo(marker, to, ctx)
            at = to
            if (s.seatsAt(to).isNotEmpty()) return s
        }
        return s
    }

    private fun fly(state: GameState, marker: MonsterMarkerId, position: AreaId, ctx: RuleContext): MonsterMove {
        val board = ctx.content.board
        val occupiedStreets = state.seatsInPlay.map { state.investigator(it).position }.filter { board.area(it).kind == AreaKind.STREET }.toSet()
        val candidates = if (position == board.sky) {
            occupiedStreets
        } else {
            board.neighbors(position).filter { it in occupiedStreets }.toSet()
        }
        if (candidates.isEmpty()) {
            return MonsterMove.Moved(if (position == board.sky) state else state.moveMonsterTo(marker, board.sky, ctx))
        }
        val lowestSneak = candidates.associateWith { street ->
            state.seatsAt(street).minOf { state.investigator(it).skills.sneak }
        }
        val lowest = lowestSneak.values.min()
        return MonsterMove.toOneOf(state, marker, lowestSneak.filterValues { it == lowest }.keys, ctx)
    }
}

/** What moving one monster came to: done, or the first player must pick among [Choose.choices]. */
sealed interface MonsterMove {
    data class Moved(val state: GameState) : MonsterMove

    data class Choose(val state: GameState, val choices: Set<AreaId>) : MonsterMove

    companion object {
        /** Moves [marker] to the single destination, or asks the first player to pick one. */
        fun toOneOf(state: GameState, marker: MonsterMarkerId, destinations: Set<AreaId>, ctx: RuleContext): MonsterMove =
            when (destinations.size) {
                0 -> Moved(state)
                1 -> Moved(state.moveMonsterTo(marker, destinations.single(), ctx))
                else -> Choose(state, destinations)
            }
    }
}

/** Moves [marker] from wherever it is to [to], with a [MonsterMoved] event. */
fun GameState.moveMonsterTo(marker: MonsterMarkerId, to: AreaId, ctx: RuleContext): GameState {
    val from = checkNotNull(board.monsters[marker]) { "monster '${marker.value}' is not on the board" }
    ctx.emit(MonsterMoved(marker, from, to))
    return moveMonster(marker, to)
}
