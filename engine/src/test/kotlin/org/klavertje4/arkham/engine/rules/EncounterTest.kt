package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.klavertje4.arkham.engine.Engine
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.engineWithEncounter
import org.klavertje4.arkham.engine.TestGames.engineWithGateCards
import org.klavertje4.arkham.engine.TestGames.gateCard
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.ChooseOption
import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.content.Effect
import org.klavertje4.arkham.engine.content.EncounterSymbol
import org.klavertje4.arkham.engine.event.DrawnThroughGate
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.ExploredMarkerTaken
import org.klavertje4.arkham.engine.event.GateCardDrawn
import org.klavertje4.arkham.engine.event.LocationAbilityUsed
import org.klavertje4.arkham.engine.event.LocationEncounterDrawn
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateCardId
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.LocationCardId
import org.klavertje4.arkham.engine.model.OtherWorldId
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.ChooseOptionPrompt
import org.klavertje4.arkham.engine.prompt.ChooseOptionReason
import org.klavertje4.arkham.engine.prompt.CloseGatePrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt

/** The Arkham Encounters and Other World Encounters phases. */
class EncounterTest {

    private val newspaper = AreaId("newspaper")
    private val northside = AreaId("northside-street")
    private val woods = AreaId("woods")
    private val southChurch = AreaId("south-church")
    private val hospital = AreaId("st-marys-hospital")
    private val yuggoth = OtherWorldId("yuggoth")
    private val yuggoth1 = AreaId("yuggoth-1")
    private val abyss1 = AreaId("abyss-1")
    private val yuggothGate = GateMarkerId("yuggoth-1")
    private val yuggothGate2 = GateMarkerId("yuggoth-2")

    private val gainADollar = listOf(Effect.Gain(Amounts(money = 1)))

    private data class Run(val state: GameState, val events: List<Event>, val engine: Engine)

    /** Runs from the end of Movement through both encounter phases. */
    private fun encounters(
        vararg investigators: InvestigatorState,
        board: BoardState = BoardState(),
        engine: Engine = engineWithEncounter(newspaper, gainADollar),
        gateDeck: List<GateCardId> = emptyList(),
    ): Run {
        val start = TestGames.state(investigators = investigators.toList(), phase = Phase.MOVEMENT, board = board)
            .copy(gateDeck = gateDeck)
        val events = mutableListOf<Event>()
        return Run(engine.run(start, events), events, engine)
    }

    private fun GameState.turnIsOver() {
        phase shouldBe Phase.UPKEEP
        awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    // --- Arkham -----------------------------------------------------------------------------------

    @Test
    fun `an investigator at a location draws from the neighborhood's deck and resolves the entry for it`() {
        val (state, events) = encounters(investigator(position = newspaper))
        events.filterIsInstance<LocationEncounterDrawn>() shouldContainExactly listOf(
            LocationEncounterDrawn(0, newspaper, LocationCardId("test-card")),
        )
        state.investigator(0).money shouldBe 1
        state.turnIsOver()
    }

    @Test
    fun `investigators in streets have no Arkham encounter`() {
        val (state, events) = encounters(investigator(position = northside))
        events.filterIsInstance<LocationEncounterDrawn>().shouldBeEmpty()
        state.investigator(0).money shouldBe 0
        state.turnIsOver()
    }

    @Test
    fun `every seat has an encounter in turn order`() {
        val (_, events) = encounters(investigator(position = newspaper), investigator(position = northside), investigator(position = newspaper))
        events.filterIsInstance<LocationEncounterDrawn>().map { it.seat } shouldContainExactly listOf(0, 2)
    }

    @Test
    fun `an open gate without an explored marker draws the investigator through, not delayed`() {
        val board = BoardState(gates = mapOf(woods to yuggothGate))
        val (state, events) = encounters(investigator(position = woods), board = board)
        state.investigator(0).position shouldBe yuggoth1
        state.investigator(0).delayed shouldBe false
        events.filterIsInstance<DrawnThroughGate>() shouldContainExactly listOf(DrawnThroughGate(0, woods, yuggoth1, delayed = false))
        events.filterIsInstance<LocationEncounterDrawn>().shouldBeEmpty()
    }

    @Test
    fun `with an explored marker the investigator stays by the open gate`() {
        val board = BoardState(gates = mapOf(woods to yuggothGate))
        val (state, events) = encounters(investigator(position = woods).copy(explored = true), board = board)
        state.investigator(0).position shouldBe woods
        state.investigator(0).explored shouldBe true
        events.filterIsInstance<LocationEncounterDrawn>().shouldBeEmpty()
        state.awaiting.shouldBeInstanceOf<CloseGatePrompt>()
    }

    @Test
    fun `the base content resolves an encounter at every location`() {
        for (location in content.board.areas.filter { it.kind == AreaKind.LOCATION }) {
            val (state, events) = encounters(investigator(position = location.id), engine = engine)
            if (location.id in content.locationAbilities) {
                state.awaiting.shouldBeInstanceOf<ChooseOptionPrompt>()
            } else {
                events.filterIsInstance<LocationEncounterDrawn>().single().location shouldBe location.id
            }
        }
    }

    // --- location abilities ------------------------------------------------------------------------

    @Test
    fun `at a location with an ability the investigator chooses between an encounter and its options`() {
        val (state, _) = encounters(investigator(position = hospital).copy(money = 1), engine = engineWithEncounter(hospital, gainADollar))
        state.awaiting shouldBe ChooseOptionPrompt(
            0,
            ChooseOptionReason.ENCOUNTER_OR_LOCATION_ABILITY,
            listOf(ArkhamEncounterFrame.HAVE_AN_ENCOUNTER, "Medical Care: Regain 1 Stamina"),
        )
    }

    @Test
    fun `choosing the encounter draws a card as usual`() {
        val (state, _, engine) = encounters(investigator(position = hospital), engine = engineWithEncounter(hospital, gainADollar))
        val (after, events) = state.play(ChooseOption(0, 0), engine)
        events.filterIsInstance<LocationEncounterDrawn>().single().location shouldBe hospital
        after.investigator(0).money shouldBe 1
        after.turnIsOver()
    }

    @Test
    fun `St Mary's restores Stamina to its maximum for $2`() {
        val wounded = investigator(position = hospital).copy(money = 3, stamina = 1)
        val (state, _, engine) = encounters(wounded, engine = engineWithEncounter(hospital, gainADollar))
        val (after, events) = state.play(ChooseOption(0, 2), engine)
        after.investigator(0).stamina shouldBe 5
        after.investigator(0).money shouldBe 1
        events.filterIsInstance<LocationAbilityUsed>() shouldContainExactly listOf(
            LocationAbilityUsed(0, hospital, "Pay \$2 to restore Stamina to its maximum"),
        )
        events.filterIsInstance<LocationEncounterDrawn>().shouldBeEmpty()
        after.turnIsOver()
    }

    @Test
    fun `Arkham Asylum gives back 1 Sanity for free`() {
        val asylum = AreaId("arkham-asylum")
        val shaken = investigator(position = asylum).copy(sanity = 2)
        val (state, _, engine) = encounters(shaken, engine = engineWithEncounter(asylum, gainADollar))
        val (after, _) = state.play(ChooseOption(0, 1), engine)
        after.investigator(0).sanity shouldBe 3
    }

    // --- Other Worlds ------------------------------------------------------------------------------

    private val red = gateCard("red", EncounterSymbol.RED, other = gainADollar)
    private val green = gateCard("green", EncounterSymbol.GREEN, other = gainADollar)
    private val blue = gateCard(
        "blue",
        EncounterSymbol.BLUE,
        encounters = mapOf(yuggoth to listOf(Effect.Gain(Amounts(clues = 2)))),
        other = gainADollar,
    )
    private val gateEngine = engineWithGateCards(red, green, blue)

    @Test
    fun `gate cards are drawn until one matches the world, and all go to the bottom`() {
        // Yuggoth is blue and yellow
        val (state, events) = encounters(investigator(position = yuggoth1), engine = gateEngine, gateDeck = listOf(red.id, green.id, blue.id))
        events.filterIsInstance<GateCardDrawn>() shouldContainExactly listOf(
            GateCardDrawn(0, red.id, match = false),
            GateCardDrawn(0, green.id, match = false),
            GateCardDrawn(0, blue.id, match = true),
        )
        state.gateDeck shouldBe listOf(red.id, green.id, blue.id)
        state.investigator(0).clues shouldBe 2
        state.turnIsOver()
    }

    @Test
    fun `a world without its own entry reads the Other entry`() {
        // the Abyss is blue and red: the red card matches first
        val (state, _) = encounters(investigator(position = abyss1), engine = gateEngine, gateDeck = listOf(red.id, blue.id))
        state.investigator(0).money shouldBe 1
        state.gateDeck shouldBe listOf(blue.id, red.id)
    }

    @Test
    fun `an investigator drawn through in Arkham has an Other World encounter the same turn`() {
        val board = BoardState(gates = mapOf(woods to yuggothGate))
        val (state, events) = encounters(investigator(position = woods), board = board, engine = gateEngine, gateDeck = listOf(blue.id))
        state.investigator(0).position shouldBe yuggoth1
        events.filterIsInstance<GateCardDrawn>() shouldContainExactly listOf(GateCardDrawn(0, blue.id, match = true))
    }

    @Test
    fun `an encounter can return the investigator to Arkham, choosing between open gates`() {
        val back = gateCard("back", EncounterSymbol.BLUE, other = listOf(Effect.ReturnToArkham))
        val board = BoardState(gates = mapOf(woods to yuggothGate, southChurch to yuggothGate2))
        val (state, _, engine) = encounters(investigator(position = yuggoth1), board = board, engine = engineWithGateCards(back), gateDeck = listOf(back.id))
        state.awaiting shouldBe ChooseAreaPrompt(0, ChooseAreaReason.RETURN_FROM_OTHER_WORLD, setOf(woods, southChurch))

        val (after, events) = state.play(ChooseArea(0, southChurch), engine)
        after.investigator(0).position shouldBe southChurch
        after.investigator(0).explored shouldBe true
        events.filterIsInstance<ExploredMarkerTaken>() shouldContainExactly listOf(ExploredMarkerTaken(0, southChurch))
    }

    @Test
    fun `an investigator lost earlier in the encounter is not returned to Arkham`() {
        val lost = gateCard("lost", EncounterSymbol.BLUE, other = listOf(Effect.LostInTimeAndSpace, Effect.ReturnToArkham))
        val board = BoardState(gates = mapOf(woods to yuggothGate))
        val (state, _) = encounters(investigator(position = yuggoth1), board = board, engine = engineWithGateCards(lost), gateDeck = listOf(lost.id))
        state.investigator(0).position shouldBe content.board.lostInTimeAndSpace
    }

    @Test
    fun `investigators in Arkham have no Other World encounter`() {
        val (_, events) = encounters(investigator(position = northside), engine = gateEngine, gateDeck = listOf(blue.id))
        events.filterIsInstance<GateCardDrawn>().shouldBeEmpty()
    }

    @Test
    fun `a new game shuffles the whole gate deck`() {
        val (state, _) = engine.newGame(GameId("g"), 7L, listOf(TestGames.KATE))
        state.gateDeck.toSet() shouldBe content.gateCards.keys
    }
}
