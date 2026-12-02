package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.Engine
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.JOE
import org.klavertje4.arkham.engine.TestGames.KATE
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.engineWithEncounter
import org.klavertje4.arkham.engine.TestGames.gateCard
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseNewInvestigator
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.content.Effect
import org.klavertje4.arkham.engine.content.EncounterSymbol
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.Fate
import org.klavertje4.arkham.engine.event.GameEnded
import org.klavertje4.arkham.engine.event.InvestigatorFateMet
import org.klavertje4.arkham.engine.event.InvestigatorSetUp
import org.klavertje4.arkham.engine.event.LocationEncounterDrawn
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.prompt.ChooseNewInvestigatorPrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

/** What happens at 0 Sanity or Stamina. */
class FateTest {

    private val newspaper = AreaId("newspaper")
    private val yuggoth1 = AreaId("yuggoth-1")

    /** Runs the encounter phases with every encounter (Arkham and Other World) resolving [effects]. */
    private fun encounters(vararg investigators: InvestigatorState, effects: List<Effect>): Pair<GameState, List<Event>> {
        val card = gateCard("fate", EncounterSymbol.BLUE, other = effects)
        val engine = Engine(engineWithEncounter(newspaper, effects).content.copy(gateCards = mapOf(card.id to card)))
        val start = TestGames.state(investigators = investigators.toList(), phase = Phase.MOVEMENT).copy(gateDeck = listOf(card.id))
        val events = mutableListOf<Event>()
        return engine.run(start, events) to events
    }

    private fun lose(sanity: Int = 0, stamina: Int = 0) = Effect.Lose(Amounts(sanity = sanity, stamina = stamina))

    @Test
    fun `0 Sanity in Arkham means insane, to Arkham Asylum with 1 Sanity and half the clues`() {
        val (state, events) = encounters(investigator(clues = 5, position = newspaper), effects = listOf(lose(sanity = 5)))
        val investigator = state.investigator(0)
        investigator.position shouldBe ARKHAM_ASYLUM
        investigator.sanity shouldBe 1
        investigator.stamina shouldBe 5
        investigator.clues shouldBe 3
        events.filterIsInstance<InvestigatorFateMet>() shouldContainExactly listOf(InvestigatorFateMet(0, Fate.INSANE, 2, ARKHAM_ASYLUM))
    }

    @Test
    fun `0 Stamina in Arkham means unconscious, to St Mary's with 1 Stamina`() {
        val (state, events) = encounters(investigator(clues = 1, position = newspaper), effects = listOf(lose(stamina = 7)))
        state.investigator(0).position shouldBe ST_MARYS_HOSPITAL
        state.investigator(0).stamina shouldBe 1
        state.investigator(0).clues shouldBe 1
        events.filterIsInstance<InvestigatorFateMet>().single().fate shouldBe Fate.UNCONSCIOUS
    }

    @Test
    fun `a fate ends the encounter`() {
        val (state, _) = encounters(investigator(position = newspaper), effects = listOf(lose(sanity = 5), Effect.Gain(Amounts(money = 3))))
        state.investigator(0).money shouldBe 0
    }

    @Test
    fun `0 Sanity or Stamina in an Other World means lost in time and space, delayed, with at least 1 of each`() {
        val (state, events) = encounters(investigator(clues = 3, position = yuggoth1), effects = listOf(lose(stamina = 5)))
        val investigator = state.investigator(0)
        investigator.position shouldBe TestGames.content.board.lostInTimeAndSpace
        investigator.delayed shouldBe true
        investigator.stamina shouldBe 1
        investigator.sanity shouldBe 5
        investigator.clues shouldBe 2
        state.doom shouldBe 1 // Yig's Anger
        events.filterIsInstance<InvestigatorFateMet>().single().fate shouldBe Fate.LOST_IN_TIME_AND_SPACE
    }

    @Test
    fun `losing the last Sanity and Stamina at once devours the investigator`() {
        val doomed = investigator(clues = 3, position = newspaper).copy(sanity = 1, stamina = 1, money = 4)
        val (state, events) = encounters(doomed, effects = listOf(lose(sanity = 1, stamina = 1)))
        val investigator = state.investigator(0)
        investigator.devoured shouldBe true
        investigator.clues shouldBe 0
        investigator.money shouldBe 0
        events.filterIsInstance<InvestigatorFateMet>() shouldContainExactly listOf(InvestigatorFateMet(0, Fate.DEVOURED, 3, newspaper))
        state.devoured shouldBe setOf(investigator.id)
    }

    @Test
    fun `in the next Upkeep the player picks a new investigator, set up at home, who places sliders freely`() {
        val trophy = MonsterMarkerId("cultist-1")
        val doomed = investigator(position = newspaper).copy(sanity = 1, stamina = 1, monsterTrophies = listOf(trophy))
        val (state, _) = encounters(doomed, effects = listOf(lose(sanity = 1, stamina = 1)))
        state.phase shouldBe Phase.UPKEEP
        state.awaiting shouldBe ChooseNewInvestigatorPrompt(0, listOf(JOE, KATE))

        val (after, events) = state.play(ChooseNewInvestigator(0, JOE))
        val joe = TestGames.content.investigator(JOE)
        // trophies are the one thing a devoured investigator's player keeps
        after.investigator(0) shouldBe startingState(joe).copy(monsterTrophies = listOf(trophy))
        after.awaiting shouldBe SliderPrompt(0, SliderPositions(0, 0, 0), maxStops = null)
        events shouldContainExactly listOf(InvestigatorSetUp(0, JOE, joe.home, joe.money, joe.clues))
    }

    @Test
    fun `only investigators neither in play nor devoured can replace one`() {
        val doomed = investigator(position = newspaper).copy(sanity = 1, stamina = 1)
        val (turnOver, _) = encounters(doomed, investigator(position = AreaId("northside-street")).copy(id = KATE), effects = listOf(lose(sanity = 1, stamina = 1)))
        // the First Player marker has passed to seat 1, who places sliders first
        val (state, _) = turnOver.play(SetSliders(1, SliderPositions(0, 0, 0)))
        state.awaiting shouldBe ChooseNewInvestigatorPrompt(0, listOf(JOE))
        engine.apply(state, ChooseNewInvestigator(0, KATE)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `with nobody left to replace them, a devoured investigator's seat is out`() {
        val doomed = investigator(position = newspaper).copy(sanity = 1, stamina = 1)
        val start = TestGames.state(
            investigators = listOf(doomed, investigator(position = AreaId("northside-street"))),
            phase = Phase.MOVEMENT,
        ).copy(devoured = setOf(JOE, KATE))
        val events = mutableListOf<Event>()
        val state = engineWithEncounter(newspaper, listOf(lose(sanity = 1, stamina = 1))).run(start, events)
        state.phase shouldBe Phase.UPKEEP
        state.awaiting shouldBe SliderPrompt(1, SliderPositions(0, 0, 0), maxStops = 2)
    }

    @Test
    fun `a seat that is out for good is passed over in Upkeep`() {
        val start = TestGames.state(
            investigators = listOf(investigator(), investigator().copy(devoured = true), investigator()),
            phase = Phase.MYTHOS,
        ).copy(firstPlayerSeat = 2, devoured = setOf(JOE, KATE))
        // the marker passes to seat 0, so the devoured seat 1 comes next
        val first = engine.run(start, mutableListOf())
        first.awaiting?.seat shouldBe 0

        val next = first.play(SetSliders(0, SliderPositions(0, 0, 0))).first
        next.awaiting shouldBe SliderPrompt(2, SliderPositions(0, 0, 0), maxStops = 2)
    }

    @Test
    fun `a seat that is out for good is skipped by the First Player marker`() {
        val start = TestGames.state(
            investigators = listOf(investigator(), investigator().copy(devoured = true), investigator()),
            phase = Phase.MYTHOS,
        ).copy(devoured = setOf(JOE, KATE))
        val state = engine.step(start, mutableListOf())
        state.firstPlayerSeat shouldBe 2
    }

    @Test
    fun `when every seat is devoured and nobody is left to replace them, the investigators lose`() {
        val doomed = investigator(position = newspaper).copy(sanity = 1, stamina = 1)
        val start = TestGames.state(investigators = listOf(doomed), phase = Phase.MOVEMENT).copy(devoured = setOf(JOE, KATE))
        val events = mutableListOf<Event>()
        val state = engineWithEncounter(newspaper, listOf(lose(sanity = 1, stamina = 1))).run(start, events)
        val defeat = Outcome.Defeat("every investigator has been devoured")
        state.phase shouldBe Phase.GAME_OVER
        state.outcome shouldBe defeat
        state.awaiting shouldBe null
        events.last() shouldBe GameEnded(defeat)
    }

    @Test
    fun `a devoured investigator takes no further part`() {
        val devoured = investigator(position = newspaper).copy(devoured = true)
        val (state, events) = encounters(devoured, investigator(position = newspaper), effects = listOf(Effect.Gain(Amounts(money = 1))))
        events.filterIsInstance<LocationEncounterDrawn>().map { it.seat } shouldContainExactly listOf(1)
        state.investigator(0).money shouldBe 0
        state.seatsAt(newspaper) shouldContainExactly listOf(1)
    }

    @Test
    fun `losses that leave Sanity and Stamina above 0 bring no fate`() {
        val (_, events) = encounters(investigator(position = newspaper), effects = listOf(lose(sanity = 4, stamina = 4)))
        events.filterIsInstance<InvestigatorFateMet>().shouldBeEmpty()
    }
}
