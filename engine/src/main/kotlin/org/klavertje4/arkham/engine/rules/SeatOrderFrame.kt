package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.Phase

/**
 * Runs one phase's per-investigator rules for each seat in turn, clockwise from
 * the First Player (`docs/01-rules-and-entities.md` §1). Pushed when the phase
 * begins; pops once every seat has acted, which tells the engine the phase is
 * over.
 *
 * @property seats the seats still to act, in order
 */
data class SeatOrderFrame(
    val phase: Phase,
    val seats: List<Int>,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val seat = seats.firstOrNull() ?: return state.popWith(Done, ctx)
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
        Phase.UPKEEP, Phase.MOVEMENT -> listOf(eachSeat())
        Phase.MYTHOS -> listOf(MythosFrame())
        else -> emptyList()
    }
    return frames.fold(this) { s, frame -> s.push(frame) }
}

/** Every seat, clockwise from the First Player. */
fun GameState.seatsInTurnOrder(): List<Int> = List(seatCount) { (firstPlayerSeat + it) % seatCount }
