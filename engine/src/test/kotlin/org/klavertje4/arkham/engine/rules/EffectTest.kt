package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.Engine
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.engineWithEncounter
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseOption
import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.content.Effect
import org.klavertje4.arkham.engine.content.EffectOption
import org.klavertje4.arkham.engine.event.BlessingChanged
import org.klavertje4.arkham.engine.event.CheckResolved
import org.klavertje4.arkham.engine.event.DrawnThroughGate
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.GateBlocked
import org.klavertje4.arkham.engine.event.InvestigatorDelayed
import org.klavertje4.arkham.engine.event.NoGateOpened
import org.klavertje4.arkham.engine.event.OptionChosen
import org.klavertje4.arkham.engine.event.ResourcesGained
import org.klavertje4.arkham.engine.event.ResourcesLost
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.prompt.ChooseOptionPrompt
import org.klavertje4.arkham.engine.prompt.ChooseOptionReason
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

/** The encounter effect vocabulary, resolved through an Arkham encounter at the Newspaper. */
class EffectTest {

    private val newspaper = AreaId("newspaper")
    private val northside = AreaId("northside-street")
    private val yuggothGate = GateMarkerId("yuggoth-1")
    private val cultist = MonsterMarkerId("cultist-1")

    private data class Run(val state: GameState, val events: List<Event>, val engine: Engine)

    /** Runs from the end of Movement into an encounter at the Newspaper that resolves [effects]. */
    private fun encounter(
        vararg effects: Effect,
        investigator: InvestigatorState = investigator(position = newspaper),
        board: BoardState = BoardState(),
    ): Run {
        val engine = engineWithEncounter(newspaper, effects.toList())
        val start = TestGames.state(investigators = listOf(investigator), phase = Phase.MOVEMENT, board = board)
            .copy(gateStack = listOf(yuggothGate), monsterCup = listOf(cultist))
        val events = mutableListOf<Event>()
        return Run(engine.run(start, events), events, engine)
    }

    /** The encounter (and the turn) is over once the next Upkeep asks for sliders. */
    private fun GameState.encounterIsOver() {
        phase shouldBe Phase.UPKEEP
        awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    private val passing = Effect.Check(CheckKind.LUCK, modifier = 0, difficulty = 1, pass = listOf(Effect.Gain(Amounts(money = 1))), fail = listOf(Effect.Lose(Amounts(sanity = 1))))

    @Test
    fun `a passed check resolves its pass effects`() {
        // 12 dice: the fixed seed passes
        val (state, events) = encounter(passing, investigator = investigator(skill = 12, position = newspaper))
        events.filterIsInstance<CheckResolved>().single().passed shouldBe true
        state.investigator(0).money shouldBe 1
        state.investigator(0).sanity shouldBe 5
        state.encounterIsOver()
    }

    @Test
    fun `a failed check resolves its fail effects, then the effects after the check`() {
        // a -10 modifier rolls no dice and fails
        val (state, events) = encounter(passing.copy(modifier = -10), Effect.Gain(Amounts(clues = 1)))
        events.filterIsInstance<CheckResolved>().single().passed shouldBe false
        state.investigator(0).money shouldBe 0
        state.investigator(0).sanity shouldBe 4
        state.investigator(0).clues shouldBe 1
        state.encounterIsOver()
    }

    @Test
    fun `gains stop at the maximum Sanity and Stamina`() {
        val wounded = investigator(position = newspaper).copy(sanity = 4, stamina = 2)
        val (state, events) = encounter(Effect.Gain(Amounts(money = 2, clues = 1, sanity = 3, stamina = 1)), investigator = wounded)
        state.investigator(0).money shouldBe 2
        state.investigator(0).clues shouldBe 1
        state.investigator(0).sanity shouldBe 5
        state.investigator(0).stamina shouldBe 3
        events.filterIsInstance<ResourcesGained>() shouldContainExactly listOf(ResourcesGained(0, 2, 1, 1, 1))
    }

    @Test
    fun `money and clue losses stop at zero`() {
        val (state, events) = encounter(Effect.Lose(Amounts(money = 5, clues = 2)), investigator = investigator(clues = 1, position = newspaper).copy(money = 3))
        state.investigator(0).money shouldBe 0
        state.investigator(0).clues shouldBe 0
        events.filterIsInstance<ResourcesLost>() shouldContainExactly listOf(ResourcesLost(0, 3, 1, 0, 0))
    }

    @Test
    fun `restore brings Sanity or Stamina back to the maximum`() {
        val wounded = investigator(position = newspaper).copy(sanity = 1, stamina = 2)
        val (state, _) = encounter(Effect.Restore(sanity = false, stamina = true), investigator = wounded)
        state.investigator(0).sanity shouldBe 1
        state.investigator(0).stamina shouldBe 5
    }

    @Test
    fun `a choice offers only the options the investigator can pay for`() {
        val choice = Effect.Choose(
            listOf(
                EffectOption("Pay \$2", Amounts(money = 2), listOf(Effect.Gain(Amounts(clues = 1)))),
                EffectOption("Spend a clue", Amounts(clues = 1), listOf(Effect.Gain(Amounts(money = 3)))),
                EffectOption("Decline"),
            ),
        )
        val (state, _, engine) = encounter(choice, investigator = investigator(position = newspaper).copy(money = 2))
        state.awaiting shouldBe ChooseOptionPrompt(0, ChooseOptionReason.ENCOUNTER, listOf("Pay \$2", "Decline"))

        val (after, events) = state.play(ChooseOption(0, 0), engine)
        after.investigator(0).money shouldBe 0
        after.investigator(0).clues shouldBe 1
        events.filterIsInstance<OptionChosen>() shouldContainExactly listOf(OptionChosen(0, "Pay \$2"))
        after.encounterIsOver()
    }

    @Test
    fun `a choice with one affordable option takes it without asking`() {
        val choice = Effect.Choose(listOf(EffectOption("Pay \$2", Amounts(money = 2), listOf(Effect.Blessed)), EffectOption("Decline")))
        val (state, events) = encounter(choice)
        events.filterIsInstance<OptionChosen>() shouldContainExactly listOf(OptionChosen(0, "Decline"))
        state.investigator(0).blessing shouldBe Blessing.NONE
        state.encounterIsOver()
    }

    @Test
    fun `an option that is not on offer is rejected`() {
        val choice = Effect.Choose(listOf(EffectOption("Yes", effects = listOf(Effect.Blessed)), EffectOption("No")))
        val (state, _, engine) = encounter(choice)
        engine.apply(state, ChooseOption(0, 2)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `delayed, moved to the street`() {
        val (state, events) = encounter(Effect.Delayed, Effect.MoveToStreet)
        state.investigator(0).delayed shouldBe true
        state.investigator(0).position shouldBe northside
        events.filterIsInstance<InvestigatorDelayed>() shouldContainExactly listOf(InvestigatorDelayed(0))
    }

    @Test
    fun `lost in time and space, and delayed`() {
        val (state, _) = encounter(Effect.LostInTimeAndSpace)
        state.investigator(0).position shouldBe TestGames.content.board.lostInTimeAndSpace
        state.investigator(0).delayed shouldBe true
    }

    @Test
    fun `a Blessing and a Curse cancel each other`() {
        val (blessed, _) = encounter(Effect.Blessed)
        blessed.investigator(0).blessing shouldBe Blessing.BLESSED

        val (state, events) = encounter(Effect.Cursed, investigator = investigator(blessing = Blessing.BLESSED, position = newspaper))
        state.investigator(0).blessing shouldBe Blessing.NONE
        events.filterIsInstance<BlessingChanged>() shouldContainExactly listOf(BlessingChanged(0, Blessing.NONE))
    }

    @Test
    fun `a gate appearing draws the investigator through, delayed, and ends the encounter`() {
        val (state, events) = encounter(Effect.GateAppears, Effect.Gain(Amounts(money = 5)))
        state.board.gates shouldBe mapOf(newspaper to yuggothGate)
        state.board.monsters shouldBe mapOf(cultist to newspaper)
        state.doom shouldBe 1
        state.investigator(0).position shouldBe AreaId("yuggoth-1")
        state.investigator(0).delayed shouldBe true
        state.investigator(0).money shouldBe 0
        events.filterIsInstance<DrawnThroughGate>() shouldContainExactly listOf(DrawnThroughGate(0, newspaper, AreaId("yuggoth-1")))
    }

    @Test
    fun `no gate appears under an elder sign or where Kate Winthrop stands`() {
        val (sealed, sealedEvents) = encounter(Effect.GateAppears, board = BoardState(elderSigns = setOf(newspaper)))
        sealed.board.gates shouldBe emptyMap()
        sealedEvents.filterIsInstance<NoGateOpened>() shouldContainExactly listOf(NoGateOpened(newspaper, GateBlocked.ELDER_SIGN))

        val kate = investigator(position = newspaper, ability = AbilityId.SCIENCE)
        val (science, scienceEvents) = encounter(Effect.GateAppears, investigator = kate)
        science.board.gates shouldBe emptyMap()
        scienceEvents.filterIsInstance<NoGateOpened>() shouldContainExactly listOf(NoGateOpened(newspaper, GateBlocked.SCIENCE))
    }
}
