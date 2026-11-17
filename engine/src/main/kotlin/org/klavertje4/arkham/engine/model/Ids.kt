package org.klavertje4.arkham.engine.model

/**
 * Typed identifiers. All are thin wrappers over [String] (or [java.util.UUID]
 * rendered to string) so ids can never be crossed at a call site — an [AreaId]
 * is not assignable where a [MonsterId] is expected.
 *
 * Content ids (`AreaId`, `NeighborhoodId`, `OtherWorldId`, …) are the stable
 * string keys used in the JSON content files. Runtime ids (`GameId`) are minted
 * per game.
 */

@JvmInline
value class GameId(val value: String)

@JvmInline
value class AreaId(val value: String)

@JvmInline
value class NeighborhoodId(val value: String)

@JvmInline
value class OtherWorldId(val value: String)

@JvmInline
value class InvestigatorId(val value: String)

/** A kind of monster in content (e.g. `"cultist"`); several markers share it. */
@JvmInline
value class MonsterId(val value: String)

/**
 * One physical monster marker (e.g. `"cultist-3"`). The cup, the board and the
 * Outskirts hold markers; each marker is a [MonsterId] kind.
 */
@JvmInline
value class MonsterMarkerId(val value: String)

@JvmInline
value class GateMarkerId(val value: String)

@JvmInline
value class AncientOneId(val value: String) {
    companion object {
        val YIG = AncientOneId("yig")
    }
}

@JvmInline
value class MythosCardId(val value: String)

/**
 * Identifies a loaded, immutable content set (e.g. `"base@0.1"`). Stored on
 * [GameState] so an in-progress game keeps its content even if the resource
 * files change underneath it.
 */
@JvmInline
value class ContentVersion(val value: String)

/** An investigator's special ability (e.g. `"hunches"`), as named in content. */
@JvmInline
value class AbilityId(val value: String) {
    companion object {
        /** Joe Diamond: one extra die whenever he spends a clue token on a roll. */
        val HUNCHES = AbilityId("hunches")

        /** Kate Winthrop: gates and monsters cannot appear in her location. */
        val SCIENCE = AbilityId("science")
    }
}

/** A location-encounter card (e.g. `"rivertown-1"`) in a neighborhood's deck. */
@JvmInline
value class LocationCardId(val value: String)

/** A gate-encounter card (e.g. `"gate-blue-1"`) in the gate deck. */
@JvmInline
value class GateCardId(val value: String)
