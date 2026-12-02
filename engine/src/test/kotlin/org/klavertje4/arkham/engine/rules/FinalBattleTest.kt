package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.command.StopSpendingClues
import org.klavertje4.arkham.engine.event.AncientOneAwakened
import org.klavertje4.arkham.engine.event.CheckRolled
import org.klavertje4.arkham.engine.event.DoomRemoved
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.AwakenReason
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.MythosState
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.model.VictoryKind
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.klavertje4.arkham.engine.prompt.SpendCluePrompt
import org.junit.jupiter.api.Test

/** The final battle against Yig, and his rules while he sleeps. */
class FinalBattleTest {

    private val defeat = Outcome.Defeat(ALL_DEVOURED)

    private fun battle(vararg investigators: InvestigatorState, doom: Int = 10): GameState =
        TestGames.state(investigators = investigators.toList(), phase = Phase.FINAL_BATTLE)
            .copy(doom = doom, stack = listOf(FinalBattleFrame()))

    private fun GameState.run(events: MutableList<Event> = mutableListOf()) = engine.run(this, events)

    /** Keeps sliders and declines clues until [until] holds or the game ends. */
    private fun GameState.playOn(events: MutableList<Event>, until: (GameState) -> Boolean = { false }): GameState {
        var state = this
        repeat(200) {
            if (state.isOver || until(state)) return state
            val command = when (val prompt = state.awaiting) {
                is SliderPrompt -> SetSliders(prompt.seat, prompt.current)
                is SpendCluePrompt -> StopSpendingClues(prompt.seat)
                else -> error("unexpected $prompt")
            }
            val (next, more) = state.play(command)
            events += more
            state = next
        }
        error("the battle did not get there")
    }

    @Test
    fun `entering devours the lost and the already Cursed, curses the rest and discards Mythos cards in play`() {
        val card = MythosCardId("environment")
        val state = battle(
            investigator(position = content.board.lostInTimeAndSpace),
            investigator(blessing = Blessing.CURSED),
            investigator(blessing = Blessing.BLESSED),
            investigator(),
        ).copy(mythos = MythosState(environment = card)).run()

        state.seatsInPlay shouldContainExactly listOf(2, 3)
        state.investigator(2).blessing shouldBe Blessing.NONE
        state.investigator(3).blessing shouldBe Blessing.CURSED
        state.mythos.environment shouldBe null
        state.mythos.discard shouldContainExactly listOf(card)
        state.awaiting shouldBe SliderPrompt(2, SliderPositions(0, 0, 0), maxStops = 2)
    }

    @Test
    fun `with no survivors the investigators lose at once`() {
        battle(investigator(blessing = Blessing.CURSED)).run().outcome shouldBe defeat
        battle(investigator().copy(devoured = true)).run().outcome shouldBe defeat
    }

    @Test
    fun `a full set of successes per seat, eliminated ones included, removes a doom token and the rest carries over`() {
        val events = mutableListOf<Event>()
        val start = battle(investigator(skill = 40), investigator().copy(devoured = true)).run()
        val after = start.playOn(events) { it.awaiting is SliderPrompt && it.doom < 10 }

        val frame = after.stack.first() as FinalBattleFrame
        val successes = events.filterIsInstance<CheckRolled>().first { it.kind == CheckKind.COMBAT }.dice.count { it >= 6 }
        after.doom shouldBe 10 - successes / 2
        frame.pool shouldBe successes % 2
        events.filterIsInstance<DoomRemoved>().size shouldBe successes / 2
    }

    @Test
    fun `removing the last doom token banishes the Ancient One`() {
        val state = battle(investigator(skill = 60), doom = 1).run().playOn(mutableListOf())
        state.outcome shouldBe Outcome.Victory(VictoryKind.BANISH)
    }

    @Test
    fun `clues are still offered on a passed attack`() {
        val start = battle(investigator(skill = 40, clues = 1)).run()
        val (state, _) = start.play(SetSliders(0, SliderPositions(0, 0, 0)))
        val prompt = state.awaiting.shouldBeInstanceOf<SpendCluePrompt>()
        (prompt.successes >= 1) shouldBe true
    }

    @Test
    fun `Yig's attack gets harder each round until the last investigator is devoured`() {
        val events = mutableListOf<Event>()
        // skill 0: no dice, so every attack fails and each round costs 1 Sanity and 1 Stamina
        val state = battle(investigator(skill = 0)).run(events).playOn(events)

        events.filterIsInstance<CheckRolled>().filter { it.kind == CheckKind.SPEED }.map { it.modifier } shouldContainExactly
            listOf(1, 0, -1, -2, -3)
        state.outcome shouldBe defeat
    }

    @Test
    fun `either track at 0 devours during the battle`() {
        val events = mutableListOf<Event>()
        val state = battle(investigator(skill = 0).copy(sanity = 1), investigator(skill = 40))
            .run(events)
            .playOn(events) { it.investigator(0).devoured }
        state.investigator(0).devoured shouldBe true
    }

    @Test
    fun `while he sleeps Yig gains doom for a defeated Cultist and for anyone lost in time and space`() {
        val ctx = RuleContext(content, mutableListOf())
        val start = TestGames.state()
        start.loseInTimeAndSpace(0, ctx).doom shouldBe 1
        start.yigAngeredByDefeat(content.monster(org.klavertje4.arkham.engine.model.MonsterMarkerId("cultist-1")), ctx).doom shouldBe 1
        start.yigAngeredByDefeat(content.monster(org.klavertje4.arkham.engine.model.MonsterMarkerId("zombie-1")), ctx).doom shouldBe 0
    }

    @Test
    fun `successes left over in the pool count in the next round`() {
        val events = mutableListOf<Event>()
        // 8 seats, so 8 successes per doom token; only seat 0 is left to attack
        val seats = arrayOf(investigator(skill = 38)) + Array(7) { investigator().copy(devoured = true) }
        fun rolls() = events.filterIsInstance<CheckRolled>().filter { it.kind == CheckKind.COMBAT }
            .map { roll -> roll.dice.count { it >= 6 } }

        val after = battle(*seats).run(events)
            .playOn(events) { (it.stack.first() as FinalBattleFrame).round == 3 }

        val (first, second) = rolls()
        // neither roll reaches 8 alone (this seed: 4 and 6), so only a carried remainder removes doom
        ((first % 8 + second) / 8 > second / 8) shouldBe true
        after.doom shouldBe 10 - (first + second) / 8
        (after.stack.first() as FinalBattleFrame).pool shouldBe (first + second) % 8
    }

    @Test
    fun `an investigator lost in time and space can wake Yig, and is devoured as the battle begins`() {
        val events = mutableListOf<Event>()
        // no gate is open to Yuggoth, so returning from it loses seat 0
        val start = TestGames.state(
            investigators = listOf(investigator(position = AreaId("yuggoth-2")), investigator()),
        ).copy(doom = 9)

        val state = start.run(events)

        events.filterIsInstance<AncientOneAwakened>().single().reason shouldBe AwakenReason.DOOM_TRACK_FULL
        state.phase shouldBe Phase.FINAL_BATTLE
        state.investigator(0).devoured shouldBe true
        state.awaiting shouldBe SliderPrompt(1, SliderPositions(0, 0, 0), maxStops = 2)
    }
}
