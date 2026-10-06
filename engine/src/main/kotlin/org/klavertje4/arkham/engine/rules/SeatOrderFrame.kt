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

    companion object {
        /** Phases that have per-investigator rules so far. */
        private val PER_SEAT_PHASES = setOf(Phase.SETUP, Phase.UPKEEP, Phase.MOVEMENT)

        /**
         * The frame that runs [phase] for every seat of [state], or null if the
         * phase has no per-investigator rules yet.
         */
        fun forPhase(phase: Phase, state: GameState): SeatOrderFrame? =
            if (phase in PER_SEAT_PHASES) SeatOrderFrame(phase, state.seatsInTurnOrder()) else null
    }
}

/** Every seat, clockwise from the First Player. */
fun GameState.seatsInTurnOrder(): List<Int> = List(seatCount) { (firstPlayerSeat + it) % seatCount }
