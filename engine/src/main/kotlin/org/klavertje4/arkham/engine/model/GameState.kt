package org.klavertje4.arkham.engine.model

import org.klavertje4.arkham.engine.prompt.PendingPrompt
import org.klavertje4.arkham.engine.rules.Frame

/**
 * The complete state of one game, as an immutable value. Reducers produce a new
 * state with [copy].
 *
 * Through build-order step 7 (`docs/02-architecture.md` §7) it holds the
 * turn/phase loop, the RNG, the resolution stack, investigators, the board
 * (clues, gates, monsters, elder signs, closed locations), the doom and terror
 * tracks, the monster cup, the gate-marker stack, the Mythos deck and the gate
 * deck. Location decks need no state: each is shuffled before every draw. The
 * investigator card decks (items, spells, …) arrive in later steps.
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
 * @property board         what is on the board: clue tokens, gates, monsters, …
 * @property ancientOne    the Ancient One this game is played against
 * @property doom          doom tokens on its doom track; full awakens it
 * @property terror        the terror level, 0..10
 * @property monsterCup    monster markers in the cup; drawn at random, so the
 *                         order carries no information
 * @property gateStack     face-down gate markers, top first; order hidden
 * @property mythos        the Mythos deck and the cards in play
 * @property gateDeck      the gate-encounter deck, top first; order hidden.
 *                         Drawn cards go to the bottom.
 * @property devoured      investigators devoured this game, who can't be
 *                         chosen as replacements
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
    val ancientOne: AncientOneId,
    val doom: Int = 0,
    val terror: Int = 0,
    val monsterCup: List<MonsterMarkerId> = emptyList(),
    val gateStack: List<GateMarkerId> = emptyList(),
    val mythos: MythosState = MythosState(),
    val gateDeck: List<GateCardId> = emptyList(),
    val devoured: Set<InvestigatorId> = emptySet(),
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
        require(doom >= 0) { "doom cannot be negative, was $doom" }
        require(terror in 0..MAX_TERROR) { "terror $terror outside 0..$MAX_TERROR" }
    }

    /**
     * Monsters allowed in Arkham (streets, locations and the Sky) before new
     * ones go to the Outskirts: players + 3, or unlimited at terror 10.
     */
    val monsterLimit: Int? get() = if (terror >= MAX_TERROR) null else normalMonsterLimit

    /** The monster limit before terror 10 removes it: players + 3. */
    val normalMonsterLimit: Int get() = seatCount + NORMAL_MONSTER_LIMIT_BONUS

    /** Monsters the Outskirts hold before they are all returned to the cup: 8 − players. */
    val outskirtsLimit: Int get() = OUTSKIRTS_BASE - seatCount

    val isOver: Boolean get() = phase == Phase.GAME_OVER

    fun investigator(seat: Int): InvestigatorState = investigators[seat]

    fun updateInvestigator(seat: Int, update: (InvestigatorState) -> InvestigatorState): GameState =
        copy(investigators = investigators.toMutableList().also { it[seat] = update(it[seat]) })

    /** Seats of the investigators still in play (not devoured), in seat order. */
    val seatsInPlay: List<Int> get() = investigators.indices.filterNot { investigators[it].devoured }

    /** Seats of the investigators in play in [area], in seat order. */
    fun seatsAt(area: AreaId): List<Int> = seatsInPlay.filter { investigators[it].position == area }

    companion object {
        const val MAX_TERROR = 10
        private const val NORMAL_MONSTER_LIMIT_BONUS = 3
        private const val OUTSKIRTS_BASE = 8
    }
}
