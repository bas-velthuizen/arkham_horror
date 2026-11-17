package org.klavertje4.arkham.engine.content

import kotlinx.serialization.json.Json
import org.klavertje4.arkham.engine.content.dto.AncientOneJson
import org.klavertje4.arkham.engine.content.dto.AncientOnesJson
import org.klavertje4.arkham.engine.content.dto.BoardJson
import org.klavertje4.arkham.engine.content.dto.GateEncountersJson
import org.klavertje4.arkham.engine.content.dto.GateMarkerJson
import org.klavertje4.arkham.engine.content.dto.GateMarkersJson
import org.klavertje4.arkham.engine.content.dto.InvestigatorJson
import org.klavertje4.arkham.engine.content.dto.InvestigatorsJson
import org.klavertje4.arkham.engine.content.dto.LocationAbilitiesJson
import org.klavertje4.arkham.engine.content.dto.LocationDeckJson
import org.klavertje4.arkham.engine.content.dto.MonsterJson
import org.klavertje4.arkham.engine.content.dto.MonstersJson
import org.klavertje4.arkham.engine.content.dto.MythosCardJson
import org.klavertje4.arkham.engine.content.dto.MythosJson
import org.klavertje4.arkham.engine.content.dto.NeighborhoodJson
import org.klavertje4.arkham.engine.content.dto.OtherWorldJson
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.MonsterId
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.NeighborhoodId
import org.klavertje4.arkham.engine.model.OtherWorldId
import org.klavertje4.arkham.engine.model.SkillSheet
import org.klavertje4.arkham.engine.model.SliderTrack

/** Thrown when a content resource is missing, malformed, or fails validation. */
class ContentValidationException(
    val setId: String,
    val errors: List<String>,
) : RuntimeException(
    "content set '$setId' is invalid:\n" + errors.joinToString("\n") { "  - $it" },
)

/**
 * Reads static game content from classpath JSON resources under
 * `content/<set>/` and maps it into the immutable [Content] model, validating
 * referential integrity along the way.
 *
 * Loads the [Board], the investigator sheets, the monsters, the gate markers,
 * the Ancient Ones, the Mythos deck, the location decks (`locations/<deck>.json`),
 * the gate deck and the location abilities; the investigator card decks are
 * added here in later build steps. The board is validated first, because
 * everything else refers to it.
 */
object ContentLoader {

    private val json = Json {
        ignoreUnknownKeys = false
        prettyPrint = false
    }

    /** [fallback] names a set to read any file missing from [setId] from, so test sets hold only what they change. */
    fun load(setId: String = "base", fallback: String? = null): Content {
        val boardJson = readJson(setId, fallback, "board.json") { json.decodeFromString(BoardJson.serializer(), it) }
        val investigatorsJson = readJson(setId, fallback, "investigators.json") {
            json.decodeFromString(InvestigatorsJson.serializer(), it)
        }
        val errors = mutableListOf<String>()
        val board = buildBoard(setId, boardJson, errors)
            ?: throw ContentValidationException(setId, errors)
        val investigators = investigatorsJson.investigators.mapNotNull { buildInvestigator(it, board, errors) }

        val monsters = readJson(setId, fallback, "monsters.json") { json.decodeFromString(MonstersJson.serializer(), it) }
            .monsters.mapNotNull { buildMonster(it, errors) }
        val gateMarkers = readJson(setId, fallback, "gate-markers.json") { json.decodeFromString(GateMarkersJson.serializer(), it) }
            .gateMarkers.mapNotNull { buildGateMarker(it, board, errors) }
        val ancientOnes = readJson(setId, fallback, "ancient-ones.json") { json.decodeFromString(AncientOnesJson.serializer(), it) }
            .ancientOnes.mapNotNull { buildAncientOne(it, errors) }
        val mythosCards = readJson(setId, fallback, "mythos.json") { json.decodeFromString(MythosJson.serializer(), it) }
            .cards.mapNotNull { buildMythosCard(it, board, errors) }

        val encounters = EncounterLoader(board, errors)
        val locationDecks = board.neighborhoods.associate { neighborhood ->
            val deck = readJson(setId, fallback, "locations/${neighborhood.locationDeckId}.json") {
                json.decodeFromString(LocationDeckJson.serializer(), it)
            }
            if (deck.cards.isEmpty()) errors += "location deck '${neighborhood.locationDeckId}' has no cards"
            neighborhood.id to deck.cards.map { encounters.locationCard(neighborhood, it) }
        }
        val gateCards = readJson(setId, fallback, "gate-encounters.json") { json.decodeFromString(GateEncountersJson.serializer(), it) }
            .cards.mapNotNull { encounters.gateCard(it) }
        val locationAbilities = readJson(setId, fallback, "location-abilities.json") {
            json.decodeFromString(LocationAbilitiesJson.serializer(), it)
        }.abilities.map { encounters.locationAbility(it) }

        reportDuplicates("investigator", investigators.map { it.id.value }, errors)
        reportDuplicates("monster", monsters.map { it.id.value }, errors)
        reportDuplicates("gate marker", gateMarkers.map { it.id.value }, errors)
        reportDuplicates("Ancient One", ancientOnes.map { it.id.value }, errors)
        reportDuplicates("Mythos card", mythosCards.map { it.id.value }, errors)
        reportDuplicates("location card", locationDecks.values.flatten().map { it.id.value }, errors)
        reportDuplicates("gate card", gateCards.map { it.id.value }, errors)
        reportDuplicates("location ability for", locationAbilities.map { it.location.value }, errors)
        for (world in board.otherWorlds) {
            if (gateCards.none { it.color in world.encounterSymbols }) {
                errors += "no gate card matches Other World '${world.id.value}'"
            }
        }
        if (monsters.isEmpty()) errors += "no monsters"
        if (gateMarkers.isEmpty()) errors += "no gate markers"
        if (ancientOnes.isEmpty()) errors += "no Ancient Ones"
        if (mythosCards.isEmpty()) errors += "no Mythos cards"
        if (errors.isNotEmpty()) throw ContentValidationException(setId, errors)
        return Content(
            version = ContentVersion(boardJson.version),
            board = board,
            investigators = investigators.associateBy { it.id },
            monsters = monsters.associateBy { it.id },
            gateMarkers = gateMarkers.associateBy { it.id },
            ancientOnes = ancientOnes.associateBy { it.id },
            mythosCards = mythosCards.associateBy { it.id },
            locationDecks = locationDecks,
            gateCards = gateCards.associateBy { it.id },
            locationAbilities = locationAbilities.associateBy { it.location },
        )
    }

    private fun reportDuplicates(what: String, ids: List<String>, errors: MutableList<String>) {
        for (dup in ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys) errors += "duplicate $what id '$dup'"
    }

    private fun buildMonster(src: MonsterJson, errors: MutableList<String>): Monster? {
        val where = "monster '${src.id}'"
        val errorsBefore = errors.size
        val dimension = enumOrError<DimensionSymbol>(src.dimension, "$where dimension", errors)
        val movement = enumOrError<MovementType>(src.movement, "$where movement", errors)
        val abilities = src.abilities.mapNotNullTo(mutableSetOf()) {
            enumOrError<MonsterAbility>(it, "$where ability", errors)
        }
        if (src.count < 1) errors += "$where needs a positive count"
        if (src.toughness < 1) errors += "$where needs a positive toughness"
        if (src.nightmarish < 0 || src.overwhelming < 0) errors += "$where has negative Nightmarish or Overwhelming"
        if (errors.size > errorsBefore) return null
        return Monster(
            id = MonsterId(src.id),
            name = src.name,
            count = src.count,
            dimension = dimension!!,
            movement = movement!!,
            awareness = src.awareness,
            horror = src.horror?.let { Rating(it.rating, it.damage) },
            combat = Rating(src.combat.rating, src.combat.damage),
            toughness = src.toughness,
            abilities = abilities,
            nightmarish = src.nightmarish,
            overwhelming = src.overwhelming,
            mask = src.mask,
            text = src.text,
        )
    }

    private fun buildGateMarker(src: GateMarkerJson, board: Board, errors: MutableList<String>): GateMarker? {
        val where = "gate marker '${src.id}'"
        val dimension = enumOrError<DimensionSymbol>(src.dimension, "$where dimension", errors) ?: return null
        val world = OtherWorldId(src.otherWorld)
        if (board.otherWorlds.none { it.id == world }) {
            errors += "$where leads to unknown Other World '${src.otherWorld}'"
            return null
        }
        return GateMarker(GateMarkerId(src.id), world, src.closeModifier, dimension)
    }

    private fun buildAncientOne(src: AncientOneJson, errors: MutableList<String>): AncientOne? {
        if (src.doomTrack < 1) {
            errors += "Ancient One '${src.id}' needs a positive doom track"
            return null
        }
        return AncientOne(
            id = AncientOneId(src.id),
            name = src.name,
            doomTrack = src.doomTrack,
            combatRating = src.combatRating,
            maskMonsters = src.maskMonsters,
            defenses = src.defenses,
            worshippers = src.worshippers,
            power = src.power,
            startOfBattle = src.startOfBattle,
            attack = src.attack,
        )
    }

    private fun buildMythosCard(src: MythosCardJson, board: Board, errors: MutableList<String>): MythosCard? {
        val where = "Mythos card '${src.id}'"
        val errorsBefore = errors.size
        val type = enumOrError<MythosType>(src.type, "$where type", errors)
        val environment = src.environment?.let { enumOrError<EnvironmentKind>(it, "$where environment", errors) }
        if (type != null && (type == MythosType.ENVIRONMENT) != (src.environment != null)) {
            errors += "$where must name an environment kind exactly when it is an ENVIRONMENT"
        }
        for ((field, id) in listOf("gateLocation" to src.gateLocation, "clueLocation" to src.clueLocation)) {
            if (id != null && board.areaOrNull(AreaId(id))?.isUnstable != true) {
                errors += "$where $field '$id' is not an unstable location"
            }
        }
        if (type != null && type != MythosType.RUMOR && src.clueLocation == null) {
            errors += "$where needs a clueLocation unless it is a RUMOR"
        }
        if (type != null && (type == MythosType.RUMOR) != (src.activityAt != null)) {
            errors += "$where must name an activityAt street exactly when it is a RUMOR"
        }
        if (src.activityAt != null && board.areaOrNull(AreaId(src.activityAt))?.kind != AreaKind.STREET) {
            errors += "$where activityAt '${src.activityAt}' is not a street"
        }
        val black = src.blackMoves.mapNotNullTo(mutableSetOf()) { enumOrError<DimensionSymbol>(it, "$where blackMoves", errors) }
        val white = src.whiteMoves.mapNotNullTo(mutableSetOf()) { enumOrError<DimensionSymbol>(it, "$where whiteMoves", errors) }
        val both = black intersect white
        if (both.isNotEmpty()) errors += "$where lists $both in both movement boxes"
        if (errors.size > errorsBefore) return null
        return MythosCard(
            id = MythosCardId(src.id),
            name = src.name,
            type = type!!,
            environment = environment,
            gateLocation = AreaId(src.gateLocation),
            clueLocation = src.clueLocation?.let(::AreaId),
            activityAt = src.activityAt?.let(::AreaId),
            blackMoves = black,
            whiteMoves = white,
            text = src.text,
        )
    }

    private inline fun <reified E : Enum<E>> enumOrError(name: String, where: String, errors: MutableList<String>): E? =
        enumOrNull<E>(name) ?: run {
            errors += "$where has invalid value '$name'"
            null
        }

    private fun buildInvestigator(src: InvestigatorJson, board: Board, errors: MutableList<String>): Investigator? {
        val where = "investigator '${src.id}'"
        val errorsBefore = errors.size
        fun requireLocation(id: String, field: String) {
            if (board.areaOrNull(AreaId(id))?.kind != AreaKind.LOCATION) {
                errors += "$where $field '$id' is not a location"
            }
        }
        requireLocation(src.home, "home")
        src.noSetupClueAt?.let { requireLocation(it, "noSetupClueAt") }
        if (src.sanity < 1 || src.stamina < 1) errors += "$where needs positive sanity and stamina"
        if (src.focus < 0 || src.money < 0 || src.clues < 0) errors += "$where has negative focus, money or clues"
        val tracks = listOf(
            "speedSneak" to src.sliders.speedSneak,
            "fightWill" to src.sliders.fightWill,
            "loreLuck" to src.sliders.loreLuck,
        ).associate { (name, raw) -> name to sliderTrack(raw, "$where slider '$name'", errors) }
        if (errors.size > errorsBefore) return null

        return Investigator(
            id = InvestigatorId(src.id),
            name = src.name,
            occupation = src.occupation,
            sanity = src.sanity,
            stamina = src.stamina,
            focus = src.focus,
            home = AreaId(src.home),
            money = src.money,
            clues = src.clues,
            fixedItems = src.fixedItems,
            randomPossessions = src.randomPossessions,
            ability = Ability(AbilityId(src.ability.id), src.ability.name, src.ability.text),
            noSetupClueAt = src.noSetupClueAt?.let(::AreaId),
            skills = SkillSheet(tracks.getValue("speedSneak")!!, tracks.getValue("fightWill")!!, tracks.getValue("loreLuck")!!),
        )
    }

    private fun sliderTrack(raw: List<List<Int>>, where: String, errors: MutableList<String>): SliderTrack? {
        if (raw.size != SliderTrack.POSITIONS || raw.any { it.size != 2 || it.any { v -> v < 0 } }) {
            errors += "$where must have ${SliderTrack.POSITIONS} [upper, lower] pairs of non-negative values"
            return null
        }
        return SliderTrack(raw.map { it[0] to it[1] })
    }

    private fun <T> readJson(setId: String, fallback: String?, file: String, parse: (String) -> T): T {
        val path = "content/$setId/$file"
        val stream = javaClass.classLoader.getResourceAsStream(path)
            ?: fallback?.let { javaClass.classLoader.getResourceAsStream("content/$it/$file") }
            ?: throw ContentValidationException(setId, listOf("missing resource '$path'"))
        val text = stream.bufferedReader().use { it.readText() }
        return try {
            parse(text)
        } catch (e: Exception) {
            throw ContentValidationException(setId, listOf("could not parse '$path': ${e.message}"))
        }
    }

    private fun buildBoard(
        setId: String,
        src: BoardJson,
        errors: MutableList<String>,
    ): Board? {
        val errorsBefore = errors.size
        val areas = mutableListOf<Area>()
        val edges = mutableListOf<Edge>()

        // --- city limits ---
        for (cl in src.cityLimits) {
            val kind = enumOrNull<AreaKind>(cl.kind)
            if (kind == null || kind !in CITY_LIMIT_KINDS) {
                errors += "city limit '${cl.id}' has invalid kind '${cl.kind}'"
                continue
            }
            areas += Area(AreaId(cl.id), cl.name, kind, neighborhood = null, otherWorld = null)
        }
        for (needed in CITY_LIMIT_KINDS) {
            val count = areas.count { it.kind == needed }
            if (count != 1) errors += "expected exactly one $needed area, found $count"
        }

        // --- neighborhoods (street + locations, and street↔location adjacency) ---
        val neighborhoods = mutableListOf<Neighborhood>()
        for (nb in src.neighborhoods) {
            val nbId = NeighborhoodId(nb.id)
            val streetId = AreaId(nb.street.id)
            areas += Area(streetId, nb.street.name, AreaKind.STREET, nbId, otherWorld = null)

            val locationIds = mutableListOf<AreaId>()
            for (loc in nb.locations) {
                val locId = AreaId(loc.id)
                val stability = enumOrNull<Stability>(loc.stability) ?: run {
                    errors += "location '${loc.id}' has invalid stability '${loc.stability}'"
                    Stability.STABLE
                }
                if (loc.closesAtTerror != null && loc.closesAtTerror !in 1..GameState.MAX_TERROR) {
                    errors += "location '${loc.id}' closes at invalid terror level ${loc.closesAtTerror}"
                }
                areas += Area(locId, loc.name, AreaKind.LOCATION, nbId, otherWorld = null, stability, loc.closesAtTerror)
                locationIds += locId
                edges += Edge(locId, streetId, arrowSet(setId, loc.arrowToStreet, "location '${loc.id}'", errors))
                edges += Edge(streetId, locId)
            }
            validateNeighborhoodSize(nb, errors)
            neighborhoods += Neighborhood(nbId, nb.name, streetId, locationIds, nb.locationDeckId)
        }
        if (src.neighborhoods.size != EXPECTED_NEIGHBORHOODS) {
            errors += "expected $EXPECTED_NEIGHBORHOODS neighborhoods, found ${src.neighborhoods.size}"
        }

        // --- other worlds (two areas each, area1 ↔ area2) ---
        val otherWorlds = mutableListOf<OtherWorld>()
        for (ow in src.otherWorlds) {
            val owId = OtherWorldId(ow.id)
            val a1 = AreaId("${ow.id}-1")
            val a2 = AreaId("${ow.id}-2")
            areas += Area(a1, "${ow.name} (Area I)", AreaKind.OTHER_WORLD, neighborhood = null, otherWorld = owId)
            areas += Area(a2, "${ow.name} (Area II)", AreaKind.OTHER_WORLD, neighborhood = null, otherWorld = owId)
            edges += Edge(a1, a2)
            edges += Edge(a2, a1)
            otherWorlds += OtherWorld(owId, ow.name, a1, a2, symbolSet(setId, ow, errors))
        }
        if (src.otherWorlds.size != EXPECTED_OTHER_WORLDS) {
            errors += "expected $EXPECTED_OTHER_WORLDS Other Worlds, found ${src.otherWorlds.size}"
        }

        // --- street ↔ street connections ---
        for (conn in src.streetConnections) {
            edges += Edge(AreaId(conn.a), AreaId(conn.b), arrowSet(setId, conn.arrowsFromA, "connection ${conn.a}->${conn.b}", errors))
            edges += Edge(AreaId(conn.b), AreaId(conn.a), arrowSet(setId, conn.arrowsFromB, "connection ${conn.b}->${conn.a}", errors))
        }

        // --- referential integrity of every edge endpoint ---
        val areaIds = areas.mapTo(mutableSetOf()) { it.id }
        for (e in edges) {
            if (e.from !in areaIds) errors += "edge references unknown area '${e.from.value}'"
            if (e.to !in areaIds) errors += "edge references unknown area '${e.to.value}'"
        }
        val duplicateIds = areas.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        for (dup in duplicateIds) errors += "duplicate area id '${dup.value}'"

        // Board derives lookups eagerly (e.g. the single Lost in Time and Space area), so only build a valid one.
        if (errors.size > errorsBefore) return null
        return Board(areas, edges, neighborhoods, otherWorlds)
    }

    private fun validateNeighborhoodSize(nb: NeighborhoodJson, errors: MutableList<String>) {
        if (nb.locations.size !in 2..3) {
            errors += "neighborhood '${nb.id}' has ${nb.locations.size} locations (expected 2–3)"
        }
    }

    private fun arrowSet(
        setId: String,
        raw: List<String>,
        where: String,
        errors: MutableList<String>,
    ): Set<MovementArrow> = raw.mapNotNullTo(mutableSetOf()) {
        enumOrNull<MovementArrow>(it) ?: run {
            errors += "$where has invalid movement arrow '$it'"
            null
        }
    }

    private fun symbolSet(
        setId: String,
        ow: OtherWorldJson,
        errors: MutableList<String>,
    ): Set<EncounterSymbol> {
        val set = ow.encounterSymbols.mapNotNullTo(mutableSetOf()) {
            enumOrNull<EncounterSymbol>(it) ?: run {
                errors += "Other World '${ow.id}' has invalid encounter symbol '$it'"
                null
            }
        }
        if (set.isEmpty()) errors += "Other World '${ow.id}' has no encounter symbols"
        return set
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? =
        enumValues<E>().firstOrNull { it.name == name }

    private val CITY_LIMIT_KINDS = setOf(
        AreaKind.SKY, AreaKind.OUTSKIRTS, AreaKind.LOST_IN_TIME_AND_SPACE,
    )
    private const val EXPECTED_NEIGHBORHOODS = 9
    private const val EXPECTED_OTHER_WORLDS = 8
}
