package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.NeighborhoodId
import org.klavertje4.arkham.engine.model.OtherWorldId

/** What kind of place an [Area] is. */
enum class AreaKind {
    /** A named building inside a neighborhood (may hold gates/monsters). */
    LOCATION,

    /** A neighborhood's street area — the connective tissue of Arkham. */
    STREET,

    /** One of the two areas of an Other World. */
    OTHER_WORLD,

    /** City limits: the holding street flying monsters retreat to. */
    SKY,

    /** City limits: overflow when the monster limit is exceeded. */
    OUTSKIRTS,

    /** City limits: where investigators wait out a Lost-in-Time-and-Space fate. */
    LOST_IN_TIME_AND_SPACE,
}

/** Whether gates and monsters can appear at a location by card/encounter effect. */
enum class Stability {
    /** Green diamond — gates/monsters never appear here automatically. */
    STABLE,

    /** Red diamond — gates and monsters can appear; seeded with a clue at setup. */
    UNSTABLE,
}

/**
 * The colour keying a monster-movement arrow (and the two boxes on a Mythos
 * card). An edge can carry both — those arrows count as black *and* white.
 */
enum class MovementArrow { BLACK, WHITE }

/** The four Other World encounter symbols (printed as coloured shapes). */
enum class EncounterSymbol { BLUE, GREEN, RED, YELLOW }

/**
 * A single area on the board — a location, a street, an Other World area, or a
 * city-limits area.
 *
 * @property stability meaningful only for [AreaKind.LOCATION]; [Stability.STABLE]
 *   for everything else. Whether a location is currently closed is game state
 *   (`BoardState.closed`), not content.
 * @property closesAtTerror the terror level at which this location (a shop)
 *   closes for the rest of the game, if any.
 */
data class Area(
    val id: AreaId,
    val name: String,
    val kind: AreaKind,
    val neighborhood: NeighborhoodId?,
    val otherWorld: OtherWorldId?,
    val stability: Stability = Stability.STABLE,
    val closesAtTerror: Int? = null,
) {
    val isUnstable: Boolean get() = stability == Stability.UNSTABLE
}

/**
 * A directed connection from [from] to [to].
 *
 * [arrows] is empty for a plain adjacency (investigators can walk it, monsters
 * ignore it) and carries [MovementArrow.BLACK] and/or [MovementArrow.WHITE] when
 * a monster leaving [from] follows it. Investigator movement treats the graph as
 * undirected; the JSON declares each physical connection once and the loader
 * materialises both directions.
 */
data class Edge(
    val from: AreaId,
    val to: AreaId,
    val arrows: Set<MovementArrow> = emptySet(),
)

/**
 * One of Arkham's nine neighborhoods: a street area, its 2–3 locations, and the
 * id of the seven-card location-encounter deck shared by those locations.
 */
data class Neighborhood(
    val id: NeighborhoodId,
    val name: String,
    val street: AreaId,
    val locations: List<AreaId>,
    val locationDeckId: String,
)

/**
 * An Other World: two areas (`area1 → area2 → back to Arkham`) and the set of
 * encounter symbols that match gate-deck cards drawn here.
 */
data class OtherWorld(
    val id: OtherWorldId,
    val name: String,
    val area1: AreaId,
    val area2: AreaId,
    val encounterSymbols: Set<EncounterSymbol>,
)

/**
 * The immutable board graph: every [Area], the [Edge]s between them, the nine
 * [Neighborhood]s and the eight [OtherWorld]s.
 *
 * Lookups are precomputed. [neighbors] is the undirected adjacency used for
 * investigator movement; [monsterMoveTargets] is the directed, arrow-filtered
 * adjacency used for normal monster movement in the Mythos phase.
 */
class Board(
    val areas: List<Area>,
    val edges: List<Edge>,
    val neighborhoods: List<Neighborhood>,
    val otherWorlds: List<OtherWorld>,
) {
    private val areaById: Map<AreaId, Area> = areas.associateBy { it.id }

    private val undirectedAdjacency: Map<AreaId, Set<AreaId>> = buildMap<AreaId, MutableSet<AreaId>> {
        for (e in edges) {
            getOrPut(e.from) { mutableSetOf() }.add(e.to)
            getOrPut(e.to) { mutableSetOf() }.add(e.from)
        }
    }

    private val directedArrows: Map<AreaId, List<Edge>> = edges.groupBy { it.from }

    fun area(id: AreaId): Area =
        areaById[id] ?: error("no area '${id.value}' on the board")

    fun areaOrNull(id: AreaId): Area? = areaById[id]

    /** Areas an investigator can walk to from [id] (undirected, one step). */
    fun neighbors(id: AreaId): Set<AreaId> = undirectedAdjacency[id].orEmpty()

    /**
     * Areas a normal monster in [id] moves to when its dimension symbol is in
     * the [arrow]-coloured box of the drawn Mythos card. An arrow painted both
     * colours matches either box.
     */
    fun monsterMoveTargets(id: AreaId, arrow: MovementArrow): Set<AreaId> =
        directedArrows[id].orEmpty()
            .filter { arrow in it.arrows }
            .map { it.to }
            .toSet()

    fun neighborhood(id: NeighborhoodId): Neighborhood =
        neighborhoods.first { it.id == id }

    fun otherWorld(id: OtherWorldId): OtherWorld =
        otherWorlds.first { it.id == id }

    val unstableLocations: List<Area> get() = areas.filter { it.isUnstable }

    /** Locations that close when the terror level reaches [level]. */
    fun closingAtTerror(level: Int): List<AreaId> = areas.filter { it.closesAtTerror == level }.map { it.id }

    /** Every location and street in Arkham — where investigators walk. */
    val arkhamAreas: List<Area> = areas.filter { it.kind == AreaKind.LOCATION || it.kind == AreaKind.STREET }

    /** The single Lost in Time and Space area. */
    val lostInTimeAndSpace: AreaId = areas.single { it.kind == AreaKind.LOST_IN_TIME_AND_SPACE }.id

    /** The Sky, where flying monsters wait. */
    val sky: AreaId = areas.single { it.kind == AreaKind.SKY }.id

    /** The Outskirts, where monsters over the monster limit go. */
    val outskirts: AreaId = areas.single { it.kind == AreaKind.OUTSKIRTS }.id

    /** Whether [id] is an Arkham location or street. */
    fun isArkham(id: AreaId): Boolean = area(id).kind.let { it == AreaKind.LOCATION || it == AreaKind.STREET }

    /** The street of the neighborhood [location] belongs to. */
    fun streetOf(location: AreaId): AreaId =
        neighborhood(checkNotNull(area(location).neighborhood) { "'${location.value}' is not in a neighborhood" }).street
}
