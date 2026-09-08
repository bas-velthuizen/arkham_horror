package org.klavertje4.arkham.engine.model

import org.klavertje4.arkham.engine.prompt.PendingPrompt

/**
 * The complete state of one game, as an immutable value. Reducers produce a new
 * state with [copy].
 *
 * This is the **minimal core** for build-order step 1 (`docs/02-architecture.md`
 * §7): enough to drive the turn/phase loop and the RNG. Later steps grow it —
 * roughly in this order:
 * - step 2–3: `investigators: List<InvestigatorState>`, board occupancy;
 * - step 4: `doomTrack`, `terrorLevel`, `monsterCup`, `outskirts`, `sky`,
 *   `gateStack`, `activeEnvironment`, `activeRumor`;
 * - step 5: `decks` (location / gate / item / spell / …).
 *
 * See §3.1 of the architecture doc for the target shape.
 *
 * @property id            per-game runtime id
 * @property seed          the game seed; `rng` derives from it and the two
 *                         together with the command list fully reproduce the game
 * @property rng           current RNG state (advanced on every roll/draw/shuffle)
 * @property content       which immutable content set this game is bound to
 * @property phase         current turn phase
 * @property turn          1-based turn counter
 * @property firstPlayerSeat  holder of the First Player marker this turn
 * @property activeSeat    which seat is currently acting within the phase
 * @property seatCount     number of investigator seats (1..8)
 * @property awaiting      the input the engine is blocked on, or null if it can
 *                         auto-advance
 * @property outcome       how the game ended, or null until [Phase.GAME_OVER]
 */
data class GameState(
    val id: GameId,
    val seed: Long,
    val rng: RngState,
    val content: ContentVersion,
    val phase: Phase,
    val turn: Int,
    val firstPlayerSeat: Int,
    val activeSeat: Int,
    val seatCount: Int,
    val awaiting: PendingPrompt?,
    val outcome: Outcome?,
) {
    init {
        require(seatCount in 1..8) { "seatCount must be 1..8, was $seatCount" }
        require(turn >= 1) { "turn is 1-based, was $turn" }
        require(firstPlayerSeat in 0 until seatCount) {
            "firstPlayerSeat $firstPlayerSeat out of range for $seatCount seats"
        }
        require(activeSeat in 0 until seatCount) {
            "activeSeat $activeSeat out of range for $seatCount seats"
        }
    }

    val isOver: Boolean get() = phase == Phase.GAME_OVER
}
