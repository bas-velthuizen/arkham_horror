package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.GateCardId
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.MonsterId
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.NeighborhoodId
import java.util.concurrent.ConcurrentHashMap

/**
 * An immutable, loaded content set — everything static a game is bound to.
 *
 * Carries the [board], the [investigators] sheets, the [monsters], the
 * [gateMarkers], the [ancientOnes], the Mythos deck ([mythosCards]), each
 * neighborhood's location deck ([locationDecks]), the gate deck ([gateCards])
 * and the [locationAbilities]. The investigator card decks arrive in later
 * build steps. A game stores its [ContentVersion] so an in-progress game keeps
 * the content it started with.
 */
data class Content(
    val version: ContentVersion,
    val board: Board,
    val investigators: Map<InvestigatorId, Investigator>,
    val monsters: Map<MonsterId, Monster>,
    val gateMarkers: Map<GateMarkerId, GateMarker>,
    val ancientOnes: Map<AncientOneId, AncientOne>,
    val mythosCards: Map<MythosCardId, MythosCard>,
    val locationDecks: Map<NeighborhoodId, List<LocationCard>>,
    val gateCards: Map<GateCardId, GateCard>,
    val locationAbilities: Map<AreaId, LocationAbility>,
) {
    /** Every monster marker (`<monster>-1` … `<monster>-<count>`) and its kind. */
    val monsterMarkers: Map<MonsterMarkerId, Monster> = buildMap {
        for (monster in monsters.values) {
            for (n in 1..monster.count) put(MonsterMarkerId("${monster.id.value}-$n"), monster)
        }
    }

    fun investigator(id: InvestigatorId): Investigator =
        investigators[id] ?: error("no investigator '${id.value}' in content ${version.value}")

    fun monster(marker: MonsterMarkerId): Monster =
        monsterMarkers[marker] ?: error("no monster marker '${marker.value}' in content ${version.value}")

    fun gateMarker(id: GateMarkerId): GateMarker =
        gateMarkers[id] ?: error("no gate marker '${id.value}' in content ${version.value}")

    fun ancientOne(id: AncientOneId): AncientOne =
        ancientOnes[id] ?: error("no Ancient One '${id.value}' in content ${version.value}")

    fun mythosCard(id: MythosCardId): MythosCard =
        mythosCards[id] ?: error("no Mythos card '${id.value}' in content ${version.value}")

    fun locationDeck(id: NeighborhoodId): List<LocationCard> =
        locationDecks[id] ?: error("no location deck for '${id.value}' in content ${version.value}")

    fun gateCard(id: GateCardId): GateCard =
        gateCards[id] ?: error("no gate card '${id.value}' in content ${version.value}")
}

/**
 * Loads and caches content sets by id. Content is loaded once per set and shared
 * — it is deeply immutable, so sharing across games is safe.
 */
object ContentRegistry {

    private val cache = ConcurrentHashMap<String, Content>()

    fun load(setId: String = "base"): Content =
        cache.getOrPut(setId) { ContentLoader.load(setId) }

    /** Drops the cache — for tests that reload after changing a resource. */
    fun clear() = cache.clear()
}
