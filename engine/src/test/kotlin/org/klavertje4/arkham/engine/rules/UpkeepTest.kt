package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

class UpkeepTest {

    /** Runs from the end of Mythos into the next turn's Upkeep. */
    private fun upkeep(vararg investigators: InvestigatorState): GameState =
        engine.run(TestGames.state(investigators = investigators.toList(), phase = Phase.MYTHOS), mutableListOf())

    @Test
    fun `sliders may move up to Focus stops`() {
        val state = upkeep(investigator(focus = 2).copy(sliders = SliderPositions(1, 1, 1)))
        state.awaiting.shouldBeInstanceOf<SliderPrompt>().maxStops shouldBe 2

        val (after, _) = state.play(SetSliders(0, SliderPositions(0, 1, 2)))
        after.investigator(0).sliders shouldBe SliderPositions(0, 1, 2)
    }

    @Test
    fun `moving sliders further than Focus is rejected`() {
        val state = upkeep(investigator(focus = 1).copy(sliders = SliderPositions(1, 1, 1)))
        engine.apply(state, SetSliders(0, SliderPositions(3, 1, 1))).exceptionOrNull()
            .shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `an investigator back from a lost turn returns to any Arkham area`() {
        val lost = investigator(position = content.board.lostInTimeAndSpace)
        val state = upkeep(lost)

        val prompt = state.awaiting.shouldBeInstanceOf<ChooseAreaPrompt>()
        prompt.reason shouldBe ChooseAreaReason.RETURN_FROM_LOST_IN_TIME_AND_SPACE
        prompt.choices shouldBe content.board.arkhamAreas.map { it.id }.toSet()

        val (after, events) = state.play(ChooseArea(0, AreaId("woods")))
        after.investigator(0).position shouldBe AreaId("woods")
        events.filterIsInstance<InvestigatorMoved>().single().to shouldBe AreaId("woods")
        after.awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    @Test
    fun `an investigator still serving the lost turn stays put`() {
        val lost = investigator(position = content.board.lostInTimeAndSpace).copy(delayed = true)
        upkeep(lost).awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    @Test
    fun `returning to a non-Arkham area is rejected`() {
        val state = upkeep(investigator(position = content.board.lostInTimeAndSpace))
        engine.apply(state, ChooseArea(0, AreaId("yuggoth-1"))).exceptionOrNull()
            .shouldBeInstanceOf<IllegalCommandException>()
    }
}
