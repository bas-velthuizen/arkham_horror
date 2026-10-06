package org.klavertje4.arkham.engine.content

import kotlinx.serialization.json.Json
import org.klavertje4.arkham.engine.content.dto.BoardJson
import org.klavertje4.arkham.engine.content.dto.InvestigatorJson
import org.klavertje4.arkham.engine.content.dto.InvestigatorsJson
import org.klavertje4.arkham.engine.content.dto.NeighborhoodJson
import org.klavertje4.arkham.engine.content.dto.OtherWorldJson
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.InvestigatorId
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
 * Loads the [Board] and the investigator sheets; monsters, cards and Ancient
 * Ones are added here in later build steps.
 */
object ContentLoader {

    private val json = Json {
        ignoreUnknownKeys = false
        prettyPrint = false
    }

    fun load(setId: String = "base"): Content {
        val boardJson = readJson(setId, "board.json") { text ->
            json.decodeFromString(BoardJson.serializer(), text)
        }
        val investigatorsJson = readJson(setId, "investigators.json") { text ->
            json.decodeFromString(InvestigatorsJson.serializer(), text)
        }
        val errors = mutableListOf<String>()
        val board = buildBoard(setId, boardJson, errors)
            ?: throw ContentValidationException(setId, errors)
        val investigators = investigatorsJson.investigators.mapNotNull { buildInvestigator(it, board, errors) }
        val duplicateIds = investigators.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        for (dup in duplicateIds) errors += "duplicate investigator id '${dup.value}'"
        if (errors.isNotEmpty()) throw ContentValidationException(setId, errors)
        return Content(
            version = ContentVersion(boardJson.version),
            board = board,
            investigators = investigators.associateBy { it.id },
        )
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

    private fun <T> readJson(setId: String, file: String, parse: (String) -> T): T {
        val path = "content/$setId/$file"
        val stream = javaClass.classLoader.getResourceAsStream(path)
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
                areas += Area(locId, loc.name, AreaKind.LOCATION, nbId, otherWorld = null, stability = stability)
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
