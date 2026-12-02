package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.EndMovement
import org.klavertje4.arkham.engine.command.MoveTo
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.event.CluesPickedUp
import org.klavertje4.arkham.engine.event.DelayEnded
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.ExploredMarkerTaken
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.LostInTimeAndSpace
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.CloseGatePrompt
import org.klavertje4.arkham.engine.prompt.MovePrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt

class MovementTest {

    private val trainStation = AreaId("train-station")
    private val northside = AreaId("northside-street")
    private val newspaper = AreaId("newspaper")
    private val downtown = AreaId("downtown-street")
    private val woods = AreaId("woods")
    private val southChurch = AreaId("south-church")
    private val yuggoth1 = AreaId("yuggoth-1")
    private val yuggoth2 = AreaId("yuggoth-2")

    /** Runs from the end of Upkeep into Movement. */
    private fun movement(
        investigator: InvestigatorState,
        board: BoardState = BoardState(),
    ): Pair<GameState, List<Event>> {
        val events = mutableListOf<Event>()
        val start = TestGames.state(investigators = listOf(investigator), phase = Phase.UPKEEP, board = board)
        return engine.run(start, events) to events
    }

    /** Movement is over once the game has moved on to the next turn's Upkeep. */
    private fun GameState.movementIsOver() {
        phase shouldBe Phase.UPKEEP
        awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    @Test
    fun `an investigator gets Speed movement points and the adjacent areas`() {
        val (state, _) = movement(investigator(skill = 3, position = trainStation))
        state.awaiting shouldBe MovePrompt(0, trainStation, pointsLeft = 3, reachable = setOf(northside))
    }

    @Test
    fun `each step costs one point`() {
        val (state, _) = movement(investigator(skill = 3, position = trainStation))

        val (after, events) = state.play(MoveTo(0, northside))
        events.filterIsInstance<InvestigatorMoved>() shouldContainExactly listOf(InvestigatorMoved(0, trainStation, northside))
        val prompt = after.awaiting.shouldBeInstanceOf<MovePrompt>()
        prompt.position shouldBe northside
        prompt.pointsLeft shouldBe 2
        prompt.reachable shouldBe content.board.neighbors(northside)
    }

    @Test
    fun `moving to a non-adjacent area is rejected`() {
        val (state, _) = movement(investigator(position = trainStation))
        engine.apply(state, MoveTo(0, downtown)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `movement ends automatically when the points run out`() {
        val (state, _) = movement(investigator(skill = 1, position = trainStation))
        val (after, _) = state.play(MoveTo(0, northside))
        after.investigator(0).position shouldBe northside
        after.movementIsOver()
    }

    @Test
    fun `clue tokens are picked up only where movement ends`() {
        val board = BoardState(clues = mapOf(newspaper to 2))

        // passing through the Newspaper leaves its clues
        var (state, _) = movement(investigator(skill = 3, position = northside), board)
        state = state.play(MoveTo(0, newspaper)).first.play(MoveTo(0, northside)).first.play(EndMovement(0)).first
        state.board.cluesAt(newspaper) shouldBe 2

        // ending there picks them up
        val (ending, _) = movement(investigator(skill = 3, clues = 1, position = northside), board)
        val (after, events) = ending.play(MoveTo(0, newspaper)).first.play(EndMovement(0))
        after.investigator(0).clues shouldBe 3
        after.board.cluesAt(newspaper) shouldBe 0
        events.filterIsInstance<CluesPickedUp>() shouldContainExactly listOf(CluesPickedUp(0, newspaper, 2))
    }

    @Test
    fun `an investigator who doesn't move still picks up clues where they stand`() {
        val (state, _) = movement(investigator(position = newspaper), BoardState(clues = mapOf(newspaper to 1)))
        val (after, _) = state.play(EndMovement(0))
        after.investigator(0).clues shouldBe 1
    }

    @Test
    fun `leaving an area loses the explored marker`() {
        val (state, _) = movement(investigator(position = trainStation).copy(explored = true))
        val (after, _) = state.play(MoveTo(0, northside))
        after.investigator(0).explored shouldBe false
    }

    @Test
    fun `a delayed investigator stands up instead of moving`() {
        // in a street, so no Arkham encounter follows
        val (state, events) = movement(investigator(position = northside).copy(delayed = true))
        state.investigator(0).delayed shouldBe false
        state.investigator(0).position shouldBe northside
        events.filterIsInstance<DelayEnded>() shouldContainExactly listOf(DelayEnded(0))
        state.movementIsOver()
    }

    @Test
    fun `in Other World area 1 the investigator moves to area 2`() {
        val (state, _) = movement(investigator(position = yuggoth1))
        state.investigator(0).position shouldBe yuggoth2
        state.movementIsOver()
    }

    @Test
    fun `from area 2 the investigator returns through the open gate and takes an explored marker`() {
        val gates = BoardState(gates = mapOf(woods to GateMarkerId("yuggoth-1"), southChurch to GateMarkerId("abyss-1")))
        val (state, events) = movement(investigator(position = yuggoth2), gates)
        state.investigator(0).position shouldBe woods
        state.investigator(0).explored shouldBe true
        events.filterIsInstance<ExploredMarkerTaken>() shouldContainExactly listOf(ExploredMarkerTaken(0, woods))
        state.awaiting.shouldBeInstanceOf<CloseGatePrompt>() // movement is over: on to the encounter
    }

    @Test
    fun `with several gates to the world the investigator chooses where to return`() {
        val gates = BoardState(gates = mapOf(woods to GateMarkerId("yuggoth-1"), southChurch to GateMarkerId("yuggoth-2")))
        val (state, _) = movement(investigator(position = yuggoth2), gates)
        state.awaiting shouldBe ChooseAreaPrompt(0, ChooseAreaReason.RETURN_FROM_OTHER_WORLD, setOf(woods, southChurch))

        engine.apply(state, ChooseArea(0, trainStation)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
        engine.apply(state, MoveTo(0, woods)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()

        val (after, _) = state.play(ChooseArea(0, southChurch))
        after.investigator(0).position shouldBe southChurch
        after.investigator(0).explored shouldBe true
    }

    @Test
    fun `with no gate back the investigator is lost in time and space`() {
        val (state, events) = movement(investigator(position = yuggoth2))
        state.investigator(0).position shouldBe content.board.lostInTimeAndSpace
        state.investigator(0).delayed shouldBe true
        events.filterIsInstance<LostInTimeAndSpace>() shouldContainExactly listOf(LostInTimeAndSpace(0))
    }

    @Test
    fun `a lost investigator misses a turn, then returns in the following Upkeep`() {
        // turn 1 Movement: lost, and delayed
        var (state, _) = movement(investigator(position = yuggoth2))
        state = state.play(SetSliders(0, state.investigator(0).sliders)).first
        // turn 2 Movement: stands up instead of moving
        state.investigator(0).delayed shouldBe false
        state.investigator(0).position shouldBe content.board.lostInTimeAndSpace
        // turn 3 Upkeep: returns
        state.awaiting.shouldBeInstanceOf<ChooseAreaPrompt>().reason shouldBe
            ChooseAreaReason.RETURN_FROM_LOST_IN_TIME_AND_SPACE
    }
}
