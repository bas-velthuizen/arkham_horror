package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.OtherWorldId

/**
 * One gate marker: the Other World it leads to, the modifier to the check that
 * closes it, and its dimension symbol.
 */
data class GateMarker(
    val id: GateMarkerId,
    val otherWorld: OtherWorldId,
    val closeModifier: Int,
    val dimension: DimensionSymbol,
)

/**
 * An Ancient One sheet. Only [doomTrack] has rules so far; the texts are
 * implemented by later build-order steps.
 *
 * @property doomTrack    doom tokens that awaken it, and its hit points in the final battle
 * @property maskMonsters whether mask monsters go in the monster cup
 */
data class AncientOne(
    val id: AncientOneId,
    val name: String,
    val doomTrack: Int,
    val combatRating: Int,
    val maskMonsters: Boolean,
    val defenses: String,
    val worshippers: String,
    val power: String,
    val startOfBattle: String,
    val attack: String,
)

/** The three kinds of Mythos card. */
enum class MythosType {
    /** Resolves once, then is discarded. */
    HEADLINE,

    /** Stays in play until another Environment replaces it. */
    ENVIRONMENT,

    /** Stays in play until its pass or fail condition; only one at a time. */
    RUMOR,
}

/** The subtype of an Environment card. */
enum class EnvironmentKind { MYSTIC, URBAN, WEATHER }

/**
 * A Mythos card: where its gate opens, where its clue token goes, which
 * dimension symbols move along black and white arrows, and its ability text.
 * Abilities with rules are looked up by [id] in `rules.MythosAbilities`.
 *
 * @property clueLocation where the clue token goes; only a Rumor may have none
 * @property activityAt   the street where a Rumor's activity happens; Rumors only
 */
data class MythosCard(
    val id: MythosCardId,
    val name: String,
    val type: MythosType,
    val environment: EnvironmentKind?,
    val gateLocation: AreaId,
    val clueLocation: AreaId?,
    val activityAt: AreaId? = null,
    val blackMoves: Set<DimensionSymbol>,
    val whiteMoves: Set<DimensionSymbol>,
    val text: String,
)
