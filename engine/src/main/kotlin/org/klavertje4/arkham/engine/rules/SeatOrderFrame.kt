package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.Phase

/**
 * Runs one phase's per-investigator rules for each seat in turn, clockwise from
 * the First Player (`docs/01-rules-and-entities.md` §1). Pushed when the phase
 * begins; pops once every seat has acted, which tells the engine the phase is
 * over. A devoured investigator's seat is skipped, except in Upkeep, where
 * their player picks a replacement.
 *
 * @property seats the seats still to act, in order
 */
data class SeatOrderFrame(
    val phase: Phase,
    val seats: List<Int>,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val seat = seats.firstOrNull() ?: return state.popWith(Done, ctx)
        if (state.investigator(seat).devoured && phase != Phase.UPKEEP) return state.replaceTop(copy(seats = seats.drop(1)))
        return state
            .copy(activeSeat = seat)
            .replaceTop(copy(seats = seats.drop(1)))
            .push(seatFrame(seat))
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState = state

    private fun seatFrame(seat: Int): Frame = when (phase) {
        Phase.SETUP -> SliderFrame(seat, free = true)
        Phase.UPKEEP -> UpkeepFrame(seat)
        Phase.MOVEMENT -> MovementFrame(seat)
        Phase.ARKHAM_ENCOUNTERS -> ArkhamEncounterFrame(seat)
        Phase.OTHER_WORLD_ENCOUNTERS -> OtherWorldEncounterFrame(seat)
        else -> error("no per-seat rules for $phase")
    }
}

/**
 * Pushes the frames that run the phase this state has just entered — the one
 * place that maps phases to their rules. Setup places the sliders seat by seat
 * and then resolves the first Mythos card. Phases without rules yet push
 * nothing and pass straight through.
 */
fun GameState.withPhaseFrames(): GameState {
    fun eachSeat() = SeatOrderFrame(phase, seatsInTurnOrder())
    val frames = when (phase) {
        Phase.SETUP -> listOf(MythosFrame(setup = true), eachSeat()) // bottom first
        Phase.UPKEEP, Phase.MOVEMENT, Phase.ARKHAM_ENCOUNTERS, Phase.OTHER_WORLD_ENCOUNTERS -> listOf(eachSeat())
        Phase.MYTHOS -> listOf(MythosFrame())
        Phase.FINAL_BATTLE, Phase.GAME_OVER -> emptyList()
    }
    return frames.fold(this) { s, frame -> s.push(frame) }
}

/** Every seat, clockwise from the First Player. */
fun GameState.seatsInTurnOrder(): List<Int> = List(seatCount) { (firstPlayerSeat + it) % seatCount }
