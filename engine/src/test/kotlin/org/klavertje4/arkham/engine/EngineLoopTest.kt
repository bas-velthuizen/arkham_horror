package org.klavertje4.arkham.engine

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.TestGames.JOE
import org.klavertje4.arkham.engine.TestGames.KATE
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.EndMovement
import org.klavertje4.arkham.engine.command.EndPhaseAction
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.FirstPlayerPassed
import org.klavertje4.arkham.engine.event.PhaseAdvanced
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.prompt.MovePrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

class EngineLoopTest {

    private fun newGame(seed: Long = 1L): GameState {
        val (state, _) = engine.newGame(GameId("test"), seed, listOf(KATE, JOE))
        return engine.run(state, mutableListOf())
    }

    /** Keeps the current sliders, or ends movement, for whoever is prompted. */
    private fun GameState.pass(): Pair<GameState, List<Event>> = when (val prompt = awaiting) {
        is SliderPrompt -> play(SetSliders(prompt.seat, prompt.current))
        is MovePrompt -> play(EndMovement(prompt.seat))
        else -> error("unexpected prompt $prompt")
    }

    @Test
    fun `a new game starts in setup with seat 0 placing sliders freely`() {
        val state = newGame()
        state.phase shouldBe Phase.SETUP
        state.turn shouldBe 1
        state.firstPlayerSeat shouldBe 0
        state.awaiting.shouldBeInstanceOf<SliderPrompt>().run {
            seat shouldBe 0
            maxStops shouldBe null
        }
    }

    @Test
    fun `newGame is deterministic for a fixed seed`() {
        newGame(seed = 99L) shouldBe newGame(seed = 99L)
    }

    @Test
    fun `setup is followed by turn 1 Upkeep, prompting in seat order with a Focus limit`() {
        var state = newGame()
        state = state.pass().first // seat 0 setup sliders
        state.awaiting.shouldBeInstanceOf<SliderPrompt>().seat shouldBe 1

        val (upkeep, events) = state.pass()
        upkeep.phase shouldBe Phase.UPKEEP
        upkeep.turn shouldBe 1
        events.filterIsInstance<PhaseAdvanced>() shouldContainExactly
            listOf(PhaseAdvanced(Phase.SETUP, Phase.UPKEEP, turn = 1))
        upkeep.awaiting.shouldBeInstanceOf<SliderPrompt>().run {
            seat shouldBe 0
            maxStops shouldBe 1 // Kate's Focus
        }
    }

    @Test
    fun `a full turn cycles the five phases, then the First Player marker passes left`() {
        var state = newGame()
        val events = mutableListOf<Event>()
        // setup (2 seats), upkeep (2 seats), movement (2 seats)
        repeat(6) {
            val (next, more) = state.pass()
            state = next
            events += more
        }

        state.phase shouldBe Phase.UPKEEP
        state.turn shouldBe 2
        state.firstPlayerSeat shouldBe 1
        state.awaiting.shouldBeInstanceOf<SliderPrompt>().seat shouldBe 1
        events.filterIsInstance<PhaseAdvanced>().map { it.to } shouldContainExactly listOf(
            Phase.UPKEEP,
            Phase.MOVEMENT,
            Phase.ARKHAM_ENCOUNTERS,
            Phase.OTHER_WORLD_ENCOUNTERS,
            Phase.MYTHOS,
            Phase.UPKEEP,
        )
        events.filterIsInstance<FirstPlayerPassed>() shouldContainExactly listOf(FirstPlayerPassed(1))
    }

    @Test
    fun `apply rejects a command when nothing is awaited`() {
        val (state, _) = engine.newGame(GameId("test"), 1L, listOf(KATE)) // not yet run
        engine.apply(state, EndPhaseAction(seat = 0)).exceptionOrNull()
            .shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `apply rejects a command from a seat that isn't prompted`() {
        val state = newGame()
        engine.apply(state, SetSliders(seat = 1, sliders = state.investigator(1).sliders)).exceptionOrNull()
            .shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `a game bound to other content is refused by step and apply`() {
        val state = newGame()
        val foreign = state.copy(content = ContentVersion("other@1"))
        shouldThrow<IllegalArgumentException> { engine.step(foreign.copy(awaiting = null), mutableListOf()) }
        shouldThrow<IllegalArgumentException> {
            engine.apply(foreign, SetSliders(seat = 0, sliders = state.investigator(0).sliders))
        }
    }

    @Test
    fun `a game bound to this engine's content is accepted by step and apply`() {
        val state = newGame()
        state.content shouldBe engine.content.version
        shouldNotThrowAny { engine.step(TestGames.state(), mutableListOf()) }
        engine.apply(state, SetSliders(seat = 0, sliders = state.investigator(0).sliders)).isSuccess shouldBe true
    }
}
