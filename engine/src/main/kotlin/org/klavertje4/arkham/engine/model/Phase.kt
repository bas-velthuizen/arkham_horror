package org.klavertje4.arkham.engine.model

/**
 * The five turn phases of Arkham Horror, plus the two terminal / special states.
 *
 * A normal turn cycles `UPKEEP → MOVEMENT → ARKHAM_ENCOUNTERS →
 * OTHER_WORLD_ENCOUNTERS → MYTHOS`, then the First Player marker passes one seat
 * to the left and the next turn's `UPKEEP` begins.
 *
 * `FINAL_BATTLE` is entered when the Ancient One awakens; `GAME_OVER` when a
 * victory or defeat condition is met. Both are handled by later build-order
 * steps — this skeleton only cycles the five normal phases.
 */
enum class Phase {
    UPKEEP,
    MOVEMENT,
    ARKHAM_ENCOUNTERS,
    OTHER_WORLD_ENCOUNTERS,
    MYTHOS,
    FINAL_BATTLE,
    GAME_OVER,
    ;

    companion object {
        /** The five phases of a normal turn, in order. */
        val TURN_CYCLE: List<Phase> =
            listOf(UPKEEP, MOVEMENT, ARKHAM_ENCOUNTERS, OTHER_WORLD_ENCOUNTERS, MYTHOS)
    }
}
