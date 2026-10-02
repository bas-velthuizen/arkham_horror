package org.klavertje4.arkham.engine.model

/**
 * One investigator's in-game state, indexed by seat in [GameState.investigators].
 *
 * Minimal for build-order step 2: only what skill checks need. Step 3 adds the
 * skill sliders and focus (deriving [skills] from them), position, Sanity /
 * Stamina, money, possessions, and the remaining statuses.
 *
 * @property id       which investigator (content id)
 * @property skills   current skill values
 * @property clues    clue tokens held; each can be spent on a check for one extra die
 * @property blessing Blessed / Cursed status, which shifts the success threshold
 */
data class InvestigatorState(
    val id: InvestigatorId,
    val skills: Skills,
    val clues: Int = 0,
    val blessing: Blessing = Blessing.NONE,
) {
    init {
        require(clues >= 0) { "clues cannot be negative, was $clues" }
    }
}
