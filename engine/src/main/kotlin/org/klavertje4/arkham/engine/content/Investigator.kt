package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.SkillSheet

/** The special ability printed on an investigator sheet. */
data class Ability(
    val id: AbilityId,
    val name: String,
    val text: String,
)

/**
 * A printed investigator sheet: the static data `Engine.newGame` sets an
 * investigator up from.
 *
 * @property fixedItems         card ids of the fixed possessions (not validated
 *                              until the card decks exist)
 * @property randomPossessions  how many cards to draw per deck at setup
 * @property noSetupClueAt      a location that gets no clue token at setup
 *                              (Kate Winthrop's Science Building)
 */
data class Investigator(
    val id: InvestigatorId,
    val name: String,
    val occupation: String,
    val sanity: Int,
    val stamina: Int,
    val focus: Int,
    val home: AreaId,
    val money: Int,
    val clues: Int,
    val fixedItems: List<String>,
    val randomPossessions: Map<String, Int>,
    val ability: Ability,
    val noSetupClueAt: AreaId?,
    val skills: SkillSheet,
)
