package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.content.Monster
import org.klavertje4.arkham.engine.content.MovementType
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MythosCardId
import kotlin.math.max

/**
 * Mythos card abilities that have rules, keyed by card id
 * (`docs/02-architecture.md` §3.5: Kotlin handlers until an effect DSL exists).
 * A card without an entry has no effect beyond its gate, clue and monster
 * movement.
 */
object MythosAbilities {

    val BIG_STORM = MythosCardId("big-storm-sweeps-arkham")
    val FEDS_RAID = MythosCardId("feds-raid-arkham")
    val ICY_CONDITIONS = MythosCardId("icy-conditions")

    /** Headlines: resolved once when drawn. */
    val headlines: Map<MythosCardId, (GameState, RuleContext) -> GameState> = mapOf(
        // All monsters in the Sky and the Outskirts return to the cup.
        BIG_STORM to { s, ctx ->
            val board = ctx.content.board
            s.returnToCup(s.board.monstersIn(board.sky) + s.board.monstersIn(board.outskirts), ctx)
        },
        // All monsters in the streets return to the cup.
        FEDS_RAID to { s, ctx ->
            val streets = s.board.monsters.filterValues { ctx.content.board.area(it).kind == AreaKind.STREET }
            s.returnToCup(streets.keys.sortedBy { it.value }, ctx)
        },
    )

    /** Icy Conditions: investigators get 1 less movement point. */
    fun movementPoints(state: GameState, speed: Int): Int =
        if (state.mythos.environment == ICY_CONDITIONS) max(0, speed - 1) else speed

    /** Icy Conditions: fast monsters move like normal monsters. */
    fun movementType(state: GameState, monster: Monster): MovementType =
        if (monster.movement == MovementType.FAST && state.mythos.environment == ICY_CONDITIONS) {
            MovementType.NORMAL
        } else {
            monster.movement
        }
}
