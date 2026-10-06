package org.klavertje4.arkham.engine.model

import org.klavertje4.arkham.engine.prompt.PendingPrompt
import org.klavertje4.arkham.engine.rules.Frame

/**
 * The complete state of one game, as an immutable value. Reducers produce a new
 * state with [copy].
 *
 * This is the **core** through build-order step 3 (`docs/02-architecture.md`
 * §7): the turn/phase loop, the RNG, the resolution stack, investigators and
 * board occupancy. Later steps grow it — roughly in this order:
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
 * @property investigators one per seat (1..8), indexed by seat
 * @property board         what is on the board: clue tokens, open gates
 * @property stack         the resolution stack, top = last; while non-empty the
 *                         top [Frame] drives the engine (see [Frame])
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
    val investigators: List<InvestigatorState>,
    val board: BoardState,
    val stack: List<Frame>,
    val awaiting: PendingPrompt?,
    val outcome: Outcome?,
) {
    /** Number of investigator seats. */
    val seatCount: Int get() = investigators.size

    init {
        require(seatCount in 1..8) { "need 1..8 investigators, got $seatCount" }
        require(turn >= 1) { "turn is 1-based, was $turn" }
        require(firstPlayerSeat in 0 until seatCount) {
            "firstPlayerSeat $firstPlayerSeat out of range for $seatCount seats"
        }
        require(activeSeat in 0 until seatCount) {
            "activeSeat $activeSeat out of range for $seatCount seats"
        }
    }

    val isOver: Boolean get() = phase == Phase.GAME_OVER

    fun investigator(seat: Int): InvestigatorState = investigators[seat]

    fun updateInvestigator(seat: Int, update: (InvestigatorState) -> InvestigatorState): GameState =
        copy(investigators = investigators.toMutableList().also { it[seat] = update(it[seat]) })
}
