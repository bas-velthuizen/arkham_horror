package org.klavertje4.arkham.engine.model

/**
 * What is on the board right now — the mutable counterpart of the static
 * `content.Board`.
 *
 * @property clues      clue tokens per location (absent = none)
 * @property gates      the open gate marker on each location that has one
 * @property monsters   where each monster marker in play is: an Arkham area,
 *                      the Sky or the Outskirts. Markers in the cup are not here.
 * @property elderSigns locations sealed by an elder-sign token
 * @property closed     locations closed to investigators and monsters (shops
 *                      closed by the terror track, card effects)
 */
data class BoardState(
    val clues: Map<AreaId, Int> = emptyMap(),
    val gates: Map<AreaId, GateMarkerId> = emptyMap(),
    val monsters: Map<MonsterMarkerId, AreaId> = emptyMap(),
    val elderSigns: Set<AreaId> = emptySet(),
    val closed: Set<AreaId> = emptySet(),
) {
    init {
        require(clues.values.all { it > 0 }) { "clue counts must be positive (omit empty locations): $clues" }
        require(gates.keys.none { it in elderSigns }) { "a sealed location cannot hold a gate: $gates" }
    }

    fun cluesAt(area: AreaId): Int = clues[area] ?: 0

    fun withClues(area: AreaId, count: Int): BoardState =
        copy(clues = if (count == 0) clues - area else clues + (area to count))

    fun monstersIn(area: AreaId): List<MonsterMarkerId> = monsters.filterValues { it == area }.keys.sortedBy { it.value }
}
