package org.klavertje4.arkham.engine

import org.klavertje4.arkham.engine.content.ContentRegistry
import org.klavertje4.arkham.engine.content.DimensionSymbol
import org.klavertje4.arkham.engine.content.Effect
import org.klavertje4.arkham.engine.content.Encounter
import org.klavertje4.arkham.engine.content.EncounterSymbol
import org.klavertje4.arkham.engine.content.EnvironmentKind
import org.klavertje4.arkham.engine.content.GateCard
import org.klavertje4.arkham.engine.content.LocationCard
import org.klavertje4.arkham.engine.content.MythosCard
import org.klavertje4.arkham.engine.content.MythosType
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateCardId
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.LocationCardId
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.OtherWorldId
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.RngState
import org.klavertje4.arkham.engine.model.SkillSheet
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.model.SliderTrack
import org.klavertje4.arkham.engine.command.Command

/** Test fixtures: the base-content engine, and states built without setup. */
object TestGames {

    val content = ContentRegistry.load()

    val engine = Engine(content)

    val KATE = InvestigatorId("kate-winthrop")
    val JOE = InvestigatorId("joe-diamond")

    /** A slider track whose every position gives [upper] / [lower]. */
    fun flatTrack(upper: Int, lower: Int = upper) = SliderTrack(List(SliderTrack.POSITIONS) { upper to lower })

    /** An investigator whose six skills are all [skill], wherever the sliders sit. */
    fun investigator(
        skill: Int = 3,
        clues: Int = 0,
        blessing: Blessing = Blessing.NONE,
        position: AreaId = AreaId("train-station"),
        focus: Int = 2,
        ability: AbilityId? = null,
    ) = InvestigatorState(
        id = InvestigatorId("test-investigator"),
        sheet = SkillSheet(flatTrack(skill), flatTrack(skill), flatTrack(skill)),
        sliders = SliderPositions(0, 0, 0),
        focus = focus,
        maxSanity = 5,
        maxStamina = 5,
        clues = clues,
        blessing = blessing,
        position = position,
        ability = ability,
    )

    /**
     * A game state with an empty resolution stack, as if [phase] had just
     * finished. Its Mythos deck is empty unless a test supplies one, so the
     * Mythos phase passes without a card.
     */
    fun state(
        seed: Long = 1L,
        investigators: List<InvestigatorState> = List(3) { investigator() },
        phase: Phase = Phase.UPKEEP,
        board: BoardState = BoardState(),
    ) = GameState(
        id = GameId("test"),
        seed = seed,
        rng = RngState.seeded(seed),
        content = content.version,
        phase = phase,
        turn = 1,
        firstPlayerSeat = 0,
        activeSeat = 0,
        investigators = investigators,
        board = board,
        ancientOne = AncientOneId.YIG,
        stack = emptyList(),
        awaiting = null,
        outcome = null,
    )

    /** A Mythos card made up for a test. */
    fun mythosCard(
        id: String,
        type: MythosType = MythosType.HEADLINE,
        gate: AreaId = AreaId("woods"),
        clue: AreaId = AreaId("graveyard"),
        black: Set<DimensionSymbol> = emptySet(),
        white: Set<DimensionSymbol> = emptySet(),
    ) = MythosCard(
        id = MythosCardId(id),
        name = id,
        type = type,
        environment = if (type == MythosType.ENVIRONMENT) EnvironmentKind.WEATHER else null,
        gateLocation = gate,
        clueLocation = clue,
        blackMoves = black,
        whiteMoves = white,
        text = "",
    )

    /** An engine whose content also has [cards] in the Mythos deck. */
    fun engineWith(vararg cards: MythosCard) =
        Engine(content.copy(mythosCards = content.mythosCards + cards.associateBy { it.id }))

    /**
     * An engine whose location deck for [location]'s neighborhood is a single
     * card with [effects] at every location of the neighborhood.
     */
    fun engineWithEncounter(location: AreaId, effects: List<Effect>): Engine {
        val neighborhood = checkNotNull(content.board.area(location).neighborhood)
        val locations = content.board.neighborhood(neighborhood).locations
        val card = LocationCard(LocationCardId("test-card"), neighborhood, locations.associateWith { Encounter("test", effects) })
        return Engine(content.copy(locationDecks = content.locationDecks + (neighborhood to listOf(card))))
    }

    /** A gate card made up for a test. */
    fun gateCard(
        id: String,
        color: EncounterSymbol,
        encounters: Map<OtherWorldId, List<Effect>> = emptyMap(),
        other: List<Effect> = emptyList(),
    ) = GateCard(GateCardId(id), color, encounters.mapValues { Encounter(id, it.value) }, Encounter(id, other))

    /** An engine whose content also has [cards] in the gate deck. */
    fun engineWithGateCards(vararg cards: GateCard) =
        Engine(content.copy(gateCards = content.gateCards + cards.associateBy { it.id }))

    /** Applies [cmd], failing the test if it is rejected. */
    fun GameState.play(cmd: Command, with: Engine = engine): Pair<GameState, List<Event>> =
        with.apply(this, cmd).getOrThrow()
}
