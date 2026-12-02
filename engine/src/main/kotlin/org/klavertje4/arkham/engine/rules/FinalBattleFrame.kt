package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.event.DoomRemoved
import org.klavertje4.arkham.engine.event.FinalBattleRoundStarted
import org.klavertje4.arkham.engine.event.FirstPlayerPassed
import org.klavertje4.arkham.engine.event.MythosCardDiscarded
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.VictoryKind

/**
 * The final battle against Yig (`docs/01-rules-and-entities.md`, final battle).
 * Pushed by [awaken]; it never pops, only ends the game.
 *
 * On entry, investigators lost in time and space are devoured, the Environment
 * and Rumor are discarded, and every survivor is Cursed (one already Cursed is
 * devoured). Then rounds repeat:
 *
 * 1. **Refresh**: each survivor adjusts sliders; the First Player marker passes.
 * 2. **Attack**: a Combat check each. Successes are pooled; every
 *    [GameState.seatCount] of them (eliminated seats count) removes a doom token.
 *    The last token banishes Yig.
 * 3. **Yig attacks**: a Speed check, +1 in round 1 and 1 lower each round after;
 *    failing costs 1 Sanity and 1 Stamina.
 *
 * Any fate here devours ([meetFate]), and the last one is the defeat.
 *
 * @property round 0 until the battle has been entered
 * @property pool  successes not yet worth a doom token
 * @property seats the seats still to act in this stage
 */
data class FinalBattleFrame(
    val round: Int = 0,
    val stage: Stage = Stage.REFRESH,
    val seats: List<Int> = emptyList(),
    val pool: Int = 0,
) : Frame {

    enum class Stage { REFRESH, ATTACK, ANCIENT_ONE }

    override fun step(state: GameState, ctx: RuleContext): GameState {
        if (round == 0) return enter(state, ctx)
        val waiting = seats.dropWhile { state.investigator(it).devoured }
        val seat = waiting.firstOrNull() ?: return nextStage(state, ctx)
        val child = when (stage) {
            Stage.REFRESH -> SliderFrame(seat, free = false)
            Stage.ATTACK -> CheckFrame(
                seat,
                CheckKind.COMBAT,
                ctx.content.ancientOne(state.ancientOne).combatRating,
                offerCluesWhenPassed = true,
            )
            Stage.ANCIENT_ONE -> CheckFrame(seat, CheckKind.SPEED, FIRST_ATTACK_MODIFIER - (round - 1))
        }
        return state.copy(activeSeat = seat).replaceTop(copy(seats = waiting.drop(1))).push(child)
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState {
        if (result !is CheckResult) return state // sliders set
        return when (stage) {
            Stage.ATTACK -> attack(state, result.successes, ctx)
            Stage.ANCIENT_ONE ->
                if (result.passed) state else state.lose(result.seat, Amounts(sanity = 1, stamina = 1), ctx).first
            Stage.REFRESH -> error("no checks during the refresh")
        }
    }

    private fun enter(state: GameState, ctx: RuleContext): GameState {
        var s = state
        for (seat in s.seatsInPlay) {
            if (s.investigator(seat).position == ctx.content.board.lostInTimeAndSpace) s = s.devour(seat, ctx)
        }
        val inPlay = listOfNotNull(s.mythos.environment, s.mythos.rumor)
        inPlay.forEach { ctx.emit(MythosCardDiscarded(it)) }
        s = s.copy(mythos = s.mythos.copy(environment = null, rumor = null, discard = s.mythos.discard + inPlay))
        for (seat in s.seatsInPlay) {
            s = if (s.investigator(seat).blessing == Blessing.CURSED) s.devour(seat, ctx) else s.bless(seat, Blessing.CURSED, ctx)
        }
        // Every seat may have been waiting for a replacement, so no devouring above ended the game.
        if (s.seatsInPlay.isEmpty()) s.endInDefeat(ALL_DEVOURED, ctx)
        return startRound(s, 1, ctx)
    }

    private fun startRound(state: GameState, next: Int, ctx: RuleContext): GameState {
        ctx.emit(FinalBattleRoundStarted(next))
        return state.replaceTop(copy(round = next, stage = Stage.REFRESH, seats = state.seatsInTurnOrder()))
    }

    private fun nextStage(state: GameState, ctx: RuleContext): GameState = when (stage) {
        Stage.REFRESH -> {
            val first = (1..state.seatCount).map { (state.firstPlayerSeat + it) % state.seatCount }
                .first { !state.investigator(it).devoured }
            ctx.emit(FirstPlayerPassed(first))
            val passed = state.copy(firstPlayerSeat = first)
            passed.replaceTop(copy(stage = Stage.ATTACK, seats = passed.seatsInTurnOrder()))
        }
        Stage.ATTACK -> state.replaceTop(copy(stage = Stage.ANCIENT_ONE, seats = state.seatsInTurnOrder()))
        Stage.ANCIENT_ONE -> startRound(state, round + 1, ctx)
    }

    private fun attack(state: GameState, successes: Int, ctx: RuleContext): GameState {
        val total = pool + successes
        val removed = minOf(total / state.seatCount, state.doom)
        val track = ctx.content.ancientOne(state.ancientOne).doomTrack
        repeat(removed) { ctx.emit(DoomRemoved(state.doom - it - 1, track)) }
        val hit = state.copy(doom = state.doom - removed)
        if (hit.doom == 0) hit.endInVictory(VictoryKind.BANISH, ctx)
        return hit.replaceTop(copy(pool = total % state.seatCount))
    }

    private companion object {
        const val FIRST_ATTACK_MODIFIER = 1
    }
}
