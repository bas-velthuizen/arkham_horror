package org.klavertje4.arkham.engine

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.command.EndPhaseAction
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.FirstPlayerPassed
import org.klavertje4.arkham.engine.event.GameStarted
import org.klavertje4.arkham.engine.event.PhaseAdvanced
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.Phase
import org.junit.jupiter.api.Test

class EngineLoopTest {

    private fun newGame(seed: Long = 1L, seats: Int = 3) = Engine.newGame(
        id = GameId("test"),
        seed = seed,
        investigators = List(seats) { investigator() },
        content = ContentVersion("base@0.1"),
    )

    @Test
    fun `newGame starts in Upkeep of turn 1 and emits GameStarted`() {
        val (state, events) = newGame(seed = 7L, seats = 4)
        state.phase shouldBe Phase.UPKEEP
        state.turn shouldBe 1
        state.firstPlayerSeat shouldBe 0
        state.activeSeat shouldBe 0
        state.awaiting shouldBe null
        events shouldContainExactly listOf(GameStarted(7L, 4))
    }

    @Test
    fun `newGame is deterministic for a fixed seed`() {
        val (a, _) = newGame(seed = 99L)
        val (b, _) = newGame(seed = 99L)
        a shouldBe b
    }

    @Test
    fun `stepping through a turn cycles the five phases then wraps`() {
        val (start, _) = newGame(seed = 3L, seats = 3)
        val sink = mutableListOf<Event>()

        var s = start
        repeat(Phase.TURN_CYCLE.size) { s = Engine.step(s, sink) }

        // back to Upkeep, turn 2, First Player marker passed left
        s.phase shouldBe Phase.UPKEEP
        s.turn shouldBe 2
        s.firstPlayerSeat shouldBe 1
        s.activeSeat shouldBe 1

        sink.filterIsInstance<PhaseAdvanced>().map { it.to } shouldContainExactly listOf(
            Phase.MOVEMENT,
            Phase.ARKHAM_ENCOUNTERS,
            Phase.OTHER_WORLD_ENCOUNTERS,
            Phase.MYTHOS,
            Phase.UPKEEP,
        )
        sink.filterIsInstance<FirstPlayerPassed>() shouldContainExactly listOf(FirstPlayerPassed(1))
    }

    @Test
    fun `first player marker wraps around the table`() {
        val (start, _) = newGame(seed = 1L, seats = 2)
        val sink = mutableListOf<Event>()
        var s = start
        // two full turns → marker goes 0 → 1 → 0
        repeat(Phase.TURN_CYCLE.size * 2) { s = Engine.step(s, sink) }
        s.turn shouldBe 3
        s.firstPlayerSeat shouldBe 0
    }

    @Test
    fun `run refuses to loop forever while no rule blocks or ends the game`() {
        val (start, _) = newGame()
        val sink = mutableListOf<Event>()
        val error = runCatching { Engine.run(start, sink) }.exceptionOrNull()
        error.shouldBeInstanceOf<IllegalStateException>()
    }

    @Test
    fun `apply rejects a command when nothing is awaited`() {
        val (start, _) = newGame()
        val result = Engine.apply(start, EndPhaseAction(seat = 0))
        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
    }
}
