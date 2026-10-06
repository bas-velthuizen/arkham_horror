package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.flatTrack
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.command.EndPhaseAction
import org.klavertje4.arkham.engine.command.SpendClue
import org.klavertje4.arkham.engine.command.StopSpendingClues
import org.klavertje4.arkham.engine.event.CheckResolved
import org.klavertje4.arkham.engine.event.CheckRolled
import org.klavertje4.arkham.engine.event.ClueSpentOnCheck
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SkillSheet
import org.klavertje4.arkham.engine.prompt.SpendCluePrompt
import org.junit.jupiter.api.Test

class CheckFrameTest {

    /**
     * Stands in for the rule that pushed the check: records the [CheckResult]
     * handed to it, then ends the game so `Engine.run` stops there instead of
     * entering the next phase.
     */
    private data class ProbeFrame(val result: FrameResult? = null) : Frame {
        override fun step(state: GameState, ctx: RuleContext): GameState =
            state.copy(phase = Phase.GAME_OVER, outcome = Outcome.Defeat("probe finished"))

        override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext) =
            state.replaceTop(copy(result = result))
    }

    private fun start(
        seed: Long,
        investigator: InvestigatorState,
        check: CheckFrame,
    ): Pair<GameState, List<Event>> {
        val sink = mutableListOf<Event>()
        val initial = TestGames.state(seed, listOf(investigator)).push(ProbeFrame()).push(check)
        return engine.run(initial, sink) to sink
    }

    /** The first seed whose run (up to the first prompt) satisfies [predicate]. */
    private fun seedWhere(
        investigator: InvestigatorState,
        check: CheckFrame,
        predicate: (GameState, List<Event>) -> Boolean,
    ): Long = (1L..10_000L).first { seed ->
        val (state, events) = start(seed, investigator, check)
        predicate(state, events)
    }

    private fun GameState.probeResult(): CheckResult? = (stack.single() as ProbeFrame).result as CheckResult?

    private fun GameState.spendClue(): Pair<GameState, List<Event>> =
        engine.apply(this, SpendClue(seat = 0)).getOrThrow()

    private val List<Event>.rolled: CheckRolled get() = filterIsInstance<CheckRolled>().single()

    private val failing: (GameState, List<Event>) -> Boolean = { _, events -> events.rolled.successes == 0 }

    @Test
    fun `rolls skill plus modifier dice and counts fives and sixes as successes`() {
        for (seed in 1L..50L) {
            val (_, events) = start(seed, investigator(skill = 4), CheckFrame(0, CheckKind.LUCK, modifier = -1))
            val rolled = events.rolled
            rolled.dice shouldHaveSize 3
            rolled.successes shouldBe rolled.dice.count { it >= 5 }
        }
    }

    @Test
    fun `special checks roll their base skill`() {
        val willOnly = investigator().copy(sheet = SkillSheet(flatTrack(1), flatTrack(1, 4), flatTrack(1)))
        val (_, events) = start(1L, willOnly, CheckFrame(0, CheckKind.HORROR))
        events.rolled.dice shouldHaveSize 4
    }

    @Test
    fun `blessed succeeds on four or more and cursed only on six`() {
        for (blessing in Blessing.entries) {
            for (seed in 1L..50L) {
                val (_, events) = start(seed, investigator(skill = 5, blessing = blessing), CheckFrame(0, CheckKind.LORE))
                val rolled = events.rolled
                rolled.successes shouldBe rolled.dice.count { it >= blessing.successThreshold }
            }
        }
        Blessing.BLESSED.successThreshold shouldBe 4
        Blessing.CURSED.successThreshold shouldBe 6
    }

    @Test
    fun `the dice pool is clamped at zero and the check fails`() {
        val (state, events) = start(1L, investigator(skill = 1), CheckFrame(0, CheckKind.FIGHT, modifier = -3))
        events.rolled.dice.shouldBeEmpty()
        events.filterIsInstance<CheckResolved>().single().passed shouldBe false
        state.probeResult() shouldBe CheckResult(0, CheckKind.FIGHT, successes = 0, passed = false)
    }

    @Test
    fun `zero dice still offers clue spending`() {
        val (state, _) = start(1L, investigator(skill = 0, clues = 1), CheckFrame(0, CheckKind.SNEAK))
        state.awaiting.shouldBeInstanceOf<SpendCluePrompt>()
    }

    @Test
    fun `a passing check resolves without prompting even with clues`() {
        val investigator = investigator(clues = 3)
        val check = CheckFrame(0, CheckKind.WILL)
        val seed = seedWhere(investigator, check) { _, events -> events.rolled.successes >= 1 }

        val (state, events) = start(seed, investigator, check)
        state.awaiting shouldBe null
        state.probeResult()!!.passed shouldBe true
        state.investigator(0).clues shouldBe 3
        events.filterIsInstance<CheckResolved>().single().passed shouldBe true
    }

    @Test
    fun `a failing check with clues prompts to spend them`() {
        val investigator = investigator(clues = 2)
        val check = CheckFrame(0, CheckKind.LORE, difficulty = 1)
        val seed = seedWhere(investigator, check, failing)

        val (state, events) = start(seed, investigator, check)
        state.awaiting shouldBe SpendCluePrompt(
            seat = 0,
            kind = CheckKind.LORE,
            dice = events.rolled.dice,
            successes = 0,
            difficulty = 1,
            cluesAvailable = 2,
        )
        events.filterIsInstance<CheckResolved>().shouldBeEmpty()
    }

    @Test
    fun `spending a clue rolls one die, costs the clue, and adds its success`() {
        val investigator = investigator(clues = 2)
        val check = CheckFrame(0, CheckKind.LORE, difficulty = 2)
        val seed = seedWhere(investigator, check) { _, events -> events.rolled.successes < 2 }
        val (prompted, rollEvents) = start(seed, investigator, check)

        val (state, events) = prompted.spendClue()
        val spent = events.filterIsInstance<ClueSpentOnCheck>().single()
        spent.dice shouldHaveSize 1
        spent.successes shouldBe rollEvents.rolled.successes + spent.dice.count { it >= 5 }
        state.investigator(0).clues shouldBe 1
    }

    @Test
    fun `the engine stops prompting once the check passes`() {
        val investigator = investigator(clues = 2)
        val check = CheckFrame(0, CheckKind.LORE)
        val seed = seedWhere(investigator, check) { state, events ->
            failing(state, events) && state.spendClue().second.filterIsInstance<ClueSpentOnCheck>().single().dice.single() >= 5
        }

        val (state, events) = start(seed, investigator, check).first.spendClue()
        state.awaiting shouldBe null
        state.investigator(0).clues shouldBe 1
        state.probeResult() shouldBe CheckResult(0, CheckKind.LORE, successes = 1, passed = true)
        events.filterIsInstance<CheckResolved>().single().passed shouldBe true
    }

    @Test
    fun `the engine stops prompting when clues run out`() {
        val investigator = investigator(clues = 1)
        val check = CheckFrame(0, CheckKind.LORE)
        val seed = seedWhere(investigator, check) { state, events ->
            failing(state, events) && state.spendClue().second.filterIsInstance<ClueSpentOnCheck>().single().dice.single() < 5
        }

        val (state, _) = start(seed, investigator, check).first.spendClue()
        state.awaiting shouldBe null
        state.investigator(0).clues shouldBe 0
        state.probeResult()!!.passed shouldBe false
    }

    @Test
    fun `stopping resolves the check and hands the result to the parent frame`() {
        val investigator = investigator(clues = 2)
        val check = CheckFrame(0, CheckKind.SPEED)
        val seed = seedWhere(investigator, check, failing)

        val (state, events) = engine.apply(start(seed, investigator, check).first, StopSpendingClues(0)).getOrThrow()
        events.filterIsInstance<CheckResolved>() shouldContainExactly
            listOf(CheckResolved(0, CheckKind.SPEED, successes = 0, passed = false))
        state.probeResult() shouldBe CheckResult(0, CheckKind.SPEED, successes = 0, passed = false)
        state.investigator(0).clues shouldBe 2
    }

    @Test
    fun `offerCluesWhenPassed prompts even after the check passes`() {
        val investigator = investigator(clues = 1)
        val check = CheckFrame(0, CheckKind.FIGHT, offerCluesWhenPassed = true)
        val seed = seedWhere(investigator, check) { _, events -> events.rolled.successes >= 1 }

        val (state, _) = start(seed, investigator, check)
        state.awaiting.shouldBeInstanceOf<SpendCluePrompt>()
    }

    @Test
    fun `commands from the wrong seat or of the wrong type are rejected`() {
        val investigators = listOf(investigator(skill = 0, clues = 1), investigator())
        val sink = mutableListOf<Event>()
        val prompted = engine.run(
            TestGames.state(1L, investigators).push(ProbeFrame()).push(CheckFrame(0, CheckKind.LUCK)),
            sink,
        )

        engine.apply(prompted, SpendClue(seat = 1)).exceptionOrNull()
            .shouldBeInstanceOf<IllegalCommandException>()
        engine.apply(prompted, EndPhaseAction(seat = 0)).exceptionOrNull()
            .shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `Hunches rolls two dice per clue spent`() {
        val joe = investigator(skill = 0, clues = 1, ability = AbilityId.HUNCHES)
        val (prompted, _) = start(1L, joe, CheckFrame(0, CheckKind.LORE))

        val (_, events) = prompted.spendClue()
        val spent = events.filterIsInstance<ClueSpentOnCheck>().single()
        spent.dice shouldHaveSize 2
        spent.successes shouldBe spent.dice.count { it >= 5 }
    }

    @Test
    fun `the same seed and commands reproduce the same events`() {
        fun play(): List<Event> {
            val (prompted, rollEvents) = start(42L, investigator(skill = 0, clues = 3), CheckFrame(0, CheckKind.LUCK, difficulty = 3))
            var state = prompted
            val events = rollEvents.toMutableList()
            while (state.awaiting != null) {
                val (next, more) = state.spendClue()
                state = next
                events += more
            }
            return events
        }
        play() shouldBe play()
    }
}
