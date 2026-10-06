package org.klavertje4.arkham.engine.model

/**
 * What is on the board right now — the mutable counterpart of the static
 * `content.Board`. Monsters, elder signs and the full gate markers arrive in
 * build-order step 4.
 *
 * @property clues      clue tokens per location (absent = none)
 * @property openGates  the Other World each open gate leads to, by location.
 *                      Step 4 replaces the value with the full gate marker.
 */
data class BoardState(
    val clues: Map<AreaId, Int> = emptyMap(),
    val openGates: Map<AreaId, OtherWorldId> = emptyMap(),
) {
    init {
        require(clues.values.all { it > 0 }) { "clue counts must be positive (omit empty locations): $clues" }
    }

    fun cluesAt(area: AreaId): Int = clues[area] ?: 0

    fun withClues(area: AreaId, count: Int): BoardState =
        copy(clues = if (count == 0) clues - area else clues + (area to count))
}
