package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.TestGames.JOE
import org.klavertje4.arkham.engine.TestGames.KATE
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.event.ClueTokenPlaced
import org.klavertje4.arkham.engine.event.InvestigatorSetUp
import org.klavertje4.arkham.engine.event.SlidersSet
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

class SetupTest {

    private val newGame = engine.newGame(GameId("test"), 1L, listOf(KATE, JOE))

    @Test
    fun `investigators start at home with their sheet's resources`() {
        val (state, events) = newGame
        val kate = state.investigator(0)
        kate.position shouldBe AreaId("science-building")
        kate.sanity shouldBe 6
        kate.stamina shouldBe 4
        kate.money shouldBe 7
        kate.clues shouldBe 2
        kate.focus shouldBe 1

        val joe = state.investigator(1)
        joe.position shouldBe AreaId("police-station")
        joe.ability shouldBe AbilityId.HUNCHES

        events.filterIsInstance<InvestigatorSetUp>() shouldContainExactly listOf(
            InvestigatorSetUp(0, KATE, AreaId("science-building"), money = 7, clues = 2),
            InvestigatorSetUp(1, JOE, AreaId("police-station"), money = 8, clues = 3),
        )
    }

    @Test
    fun `a clue token goes on every unstable location except Kate's Science Building`() {
        val (state, events) = newGame
        val expected = content.board.unstableLocations.map { it.id } - AreaId("science-building")
        expected.size shouldBe 10
        state.board.clues shouldBe expected.associateWith { 1 }
        events.filterIsInstance<ClueTokenPlaced>().map { it.area } shouldContainExactlyInAnyOrder expected
    }

    @Test
    fun `without Kate, the Science Building gets its clue`() {
        val (state, _) = engine.newGame(GameId("test"), 1L, listOf(JOE))
        state.board.cluesAt(AreaId("science-building")) shouldBe 1
    }

    @Test
    fun `setup sliders may be placed freely`() {
        val prompted = engine.run(newGame.first, mutableListOf())
        val target = SliderPositions(3, 3, 3) // 9 stops, far beyond Kate's Focus of 1

        val (state, events) = prompted.play(SetSliders(0, target))
        state.investigator(0).sliders shouldBe target
        events.filterIsInstance<SlidersSet>() shouldContainExactly listOf(SlidersSet(0, target))
        state.awaiting.shouldBeInstanceOf<SliderPrompt>().seat shouldBe 1
    }
}
