package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.event.MonsterDieRolled
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MonsterId
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.rollDie

/**
 * The movement rules of unique-movement (green-bordered) monsters, keyed by
 * monster kind. Each follows the movement text in `monsters.json`; a unique
 * monster without a handler stays put.
 */
object UniqueMovement {

    val CHTHONIAN = MonsterId("chthonian")
    val HOUND_OF_TINDALOS = MonsterId("hound-of-tindalos")

    val handlers: Map<MonsterId, (GameState, MonsterMarkerId, RuleContext) -> MonsterMove> = mapOf(
        CHTHONIAN to ::chthonian,
        HOUND_OF_TINDALOS to ::houndOfTindalos,
    )

    /**
     * Instead of moving, roll a die: on 4–6 every investigator in Arkham loses
     * 1 Stamina, which may knock them unconscious.
     */
    private fun chthonian(state: GameState, marker: MonsterMarkerId, ctx: RuleContext): MonsterMove {
        val (die, rng) = state.rng.rollDie()
        ctx.emit(MonsterDieRolled(marker, die))
        var s = state.copy(rng = rng)
        if (die >= 4) {
            for (seat in s.seatsInPlay) {
                if (!ctx.content.board.isArkham(s.investigator(seat).position)) continue
                s = s.lose(seat, Amounts(stamina = 1), ctx).first
            }
        }
        return MonsterMove.Moved(s)
    }

    /**
     * Moves straight to the location (not street) of the nearest investigator
     * in Arkham, counting steps through open areas; stays if there is none.
     */
    private fun houndOfTindalos(state: GameState, marker: MonsterMarkerId, ctx: RuleContext): MonsterMove {
        val board = ctx.content.board
        val from = checkNotNull(state.board.monsters[marker])
        val targets = state.seatsInPlay.map { state.investigator(it).position }
            .filter { board.area(it).kind == AreaKind.LOCATION }
            .toSet()
        val distances = distancesFrom(from, state, ctx).filterKeys { it in targets }
        val nearest = distances.values.minOrNull() ?: return MonsterMove.Moved(state)
        return MonsterMove.toOneOf(state, marker, distances.filterValues { it == nearest }.keys, ctx)
    }

    /** Breadth-first step counts from [from] over open Arkham areas. */
    private fun distancesFrom(from: AreaId, state: GameState, ctx: RuleContext): Map<AreaId, Int> {
        val board = ctx.content.board
        val distances = mutableMapOf(from to 0)
        val frontier = ArrayDeque(listOf(from))
        while (frontier.isNotEmpty()) {
            val at = frontier.removeFirst()
            for (next in board.neighbors(at)) {
                if (next in distances || !board.isArkham(next) || next in state.board.closed) continue
                distances[next] = distances.getValue(at) + 1
                frontier += next
            }
        }
        return distances
    }
}
