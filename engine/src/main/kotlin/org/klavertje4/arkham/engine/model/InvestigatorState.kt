package org.klavertje4.arkham.engine.model

/**
 * One investigator's in-game state, indexed by seat in [GameState.investigators].
 *
 * Set up from the investigator's sheet (`Engine.newGame`); the sheet's
 * [SkillSheet] is copied in so the state is self-contained. Possessions and
 * the remaining statuses (arrested, retainer, …) arrive with the
 * build-order steps that use them.
 *
 * @property sheet     the printed slider tracks; [skills] reads them at [sliders]
 * @property focus     slider stops the investigator may move each Upkeep
 * @property position  the area the investigator is in: an Arkham location or
 *                     street, an Other World area, or Lost in Time and Space
 * @property delayed   skips their next movement (then stands back up)
 * @property explored  holds an explored marker: has returned from the Other
 *                     World whose gate is at [position]. Lost on leaving.
 * @property fateThisTurn met a fate (insane, unconscious, …) this turn: has no
 *                     Arkham encounter. Cleared when the next Upkeep begins.
 * @property ability   the sheet's special ability, which some rules check for
 * @property clues     clue tokens held; each can be spent on a check for an extra die
 * @property blessing  Blessed / Cursed status, which shifts the success threshold
 * @property monsterTrophies monsters defeated and kept as trophies
 * @property gateTrophies markers of the gates this investigator closed
 * @property devoured  out of play: takes no further part until replaced by a
 *                     new investigator (once content has spare investigators)
 */
data class InvestigatorState(
    val id: InvestigatorId,
    val sheet: SkillSheet,
    val sliders: SliderPositions,
    val focus: Int,
    val maxSanity: Int,
    val maxStamina: Int,
    val sanity: Int = maxSanity,
    val stamina: Int = maxStamina,
    val money: Int = 0,
    val clues: Int = 0,
    val blessing: Blessing = Blessing.NONE,
    val position: AreaId,
    val delayed: Boolean = false,
    val explored: Boolean = false,
    val fateThisTurn: Boolean = false,
    val ability: AbilityId? = null,
    val monsterTrophies: List<MonsterMarkerId> = emptyList(),
    val gateTrophies: List<GateMarkerId> = emptyList(),
    val devoured: Boolean = false,
) {
    init {
        require(focus >= 0) { "focus cannot be negative, was $focus" }
        require(sanity in 0..maxSanity) { "sanity $sanity outside 0..$maxSanity" }
        require(stamina in 0..maxStamina) { "stamina $stamina outside 0..$maxStamina" }
        require(money >= 0) { "money cannot be negative, was $money" }
        require(clues >= 0) { "clues cannot be negative, was $clues" }
    }

    val skills: Skills get() = sheet.skillsAt(sliders)
}
