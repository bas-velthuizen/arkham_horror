package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engineWithEncounter
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.AttemptCloseGate
import org.klavertje4.arkham.engine.command.ChooseNewInvestigator
import org.klavertje4.arkham.engine.command.EndPhaseAction
import org.klavertje4.arkham.engine.command.SealWithClues
import org.klavertje4.arkham.engine.command.SpendClue
import org.klavertje4.arkham.engine.content.Effect
import org.klavertje4.arkham.engine.event.CheckRolled
import org.klavertje4.arkham.engine.event.GameEnded
import org.klavertje4.arkham.engine.event.LocationEncounterDrawn
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.Skill
import org.klavertje4.arkham.engine.model.VictoryKind
import org.klavertje4.arkham.engine.prompt.CloseGatePrompt
import org.klavertje4.arkham.engine.prompt.SealGatePrompt
import org.klavertje4.arkham.engine.prompt.SpendCluePrompt
import org.junit.jupiter.api.Test

/** Closing and sealing gates, and victory A and B. */
class CloseGateTest {

    private val woods = AreaId("woods")
    private val graveyard = AreaId("graveyard")
    private val gate = GateMarkerId("yuggoth-1")
    private val otherGate = GateMarkerId("abyss-1")
    private val oneGate = BoardState(gates = mapOf(woods to gate))
    private val twoGates = BoardState(gates = mapOf(woods to gate, graveyard to otherGate))
    private val engine = engineWithEncounter(woods, listOf(Effect.Delayed))

    /** Skill 30 passes any close check (for the seed used); skill 0 rolls no dice. */
    private fun closer(skill: Int = 30, clues: Int = 0) =
        investigator(skill = skill, clues = clues, position = woods).copy(explored = true)

    private fun atGate(vararg investigators: InvestigatorState, board: BoardState = twoGates): GameState =
        engine.run(
            TestGames.state(investigators = investigators.toList(), phase = Phase.MOVEMENT, board = board),
            mutableListOf(),
        )

    private fun GameState.close(skill: Skill = Skill.LORE) = play(AttemptCloseGate(0, skill), engine)

    @Test
    fun `Lore and Fight checks use the gate's close modifier`() {
        val modifier = content.gateMarker(gate).closeModifier
        for ((skill, kind) in listOf(Skill.LORE to CheckKind.LORE, Skill.FIGHT to CheckKind.FIGHT)) {
            val start = atGate(closer())
            start.awaiting shouldBe CloseGatePrompt(0, woods, modifier)
            val (after, events) = start.close(skill)
            val roll = events.filterIsInstance<CheckRolled>().single()
            roll.kind shouldBe kind
            roll.modifier shouldBe modifier
            after.board.gates.keys shouldContainExactly setOf(graveyard)
            after.investigator(0).gateTrophies shouldContainExactly listOf(gate)
            after.investigator(0).explored shouldBe false
        }
    }

    @Test
    fun `other skills are rejected`() {
        engine.apply(atGate(closer()), AttemptCloseGate(0, Skill.LUCK)).isFailure shouldBe true
    }

    @Test
    fun `failing or declining leaves the gate and the explored marker`() {
        for (command in listOf(AttemptCloseGate(0, Skill.LORE), EndPhaseAction(0))) {
            val (after, _) = atGate(closer(skill = 0)).play(command, engine)
            after.board.gates shouldBe twoGates.gates
            after.investigator(0).explored shouldBe true
        }
    }

    @Test
    fun `closing returns monsters with the gate's symbol to the cup, wherever they are`() {
        val dimension = content.gateMarker(gate).dimension
        val matching = content.monsterMarkers.filterValues { it.dimension == dimension }.keys.take(3)
        val other = content.monsterMarkers.filterValues { it.dimension != dimension }.keys.first()
        matching.size shouldBe 3
        val areas = listOf(content.board.sky, content.board.outskirts, AreaId("northside-street"))
        val board = twoGates.copy(monsters = matching.zip(areas).toMap() + (other to content.board.sky))
        val (after, _) = atGate(closer(), board = board).close()
        after.board.monsters.keys shouldContainExactly setOf(other)
        for (marker in matching) after.monsterCup shouldContain marker
    }

    @Test
    fun `five clues seal the gate, without lowering doom`() {
        val start = atGate(closer(clues = 5)).copy(doom = 3)
        val (closed, _) = start.close()
        closed.awaiting shouldBe SealGatePrompt(0, woods)
        val (sealed, _) = closed.play(SealWithClues(0), engine)
        sealed.board.elderSigns shouldBe setOf(woods)
        sealed.investigator(0).clues shouldBe 0
        sealed.doom shouldBe 3

        val (declined, _) = closed.play(EndPhaseAction(0), engine)
        declined.board.elderSigns shouldBe emptySet()
        declined.investigator(0).clues shouldBe 5
    }

    @Test
    fun `clues spent on the check no longer count toward sealing`() {
        var state = atGate(closer(skill = 0, clues = 5).copy(ability = AbilityId.HUNCHES)).close().first
        while (state.awaiting is SpendCluePrompt) state = state.play(SpendClue(0), engine).first
        state.investigator(0).gateTrophies shouldContainExactly listOf(gate) // closed, using at least one clue
        (state.awaiting is SealGatePrompt) shouldBe false
    }

    @Test
    fun `closing the last gate with a trophy per seat wins`() {
        val start = atGate(closer(), investigator().copy(gateTrophies = listOf(otherGate)), board = oneGate)
        val (after, events) = start.close()
        val victory = Outcome.Victory(VictoryKind.CLOSE_GATES)
        after.outcome shouldBe victory
        after.phase shouldBe Phase.GAME_OVER
        events.last() shouldBe GameEnded(victory)
        engine.apply(after, EndPhaseAction(0)).isFailure shouldBe true
    }

    @Test
    fun `no victory with a trophy too few, or with a gate still open`() {
        atGate(closer(), investigator(), board = oneGate).close().first.outcome shouldBe null
        atGate(closer()).close().first.outcome shouldBe null
    }

    @Test
    fun `the sixth elder sign wins`() {
        val signs = content.board.unstableLocations.map { it.id }.filterNot { it == woods || it == graveyard }.take(5)
        val (closed, _) = atGate(closer(clues = 5), board = twoGates.copy(elderSigns = signs.toSet())).close()
        closed.outcome shouldBe null
        val (after, _) = closed.play(SealWithClues(0), engine)
        after.outcome shouldBe Outcome.Victory(VictoryKind.SEAL_GATES)
    }

    @Test
    fun `the next investigator at the closed gate has a normal encounter`() {
        val (after, events) = atGate(closer(), closer()).close()
        events.filterIsInstance<LocationEncounterDrawn>().single().seat shouldBe 1
        after.investigator(1).explored shouldBe false
    }

    @Test
    fun `a replacement investigator keeps the gate trophies`() {
        val devoured = investigator().copy(devoured = true, gateTrophies = listOf(gate))
        val start = engine.run(TestGames.state(investigators = listOf(devoured), phase = Phase.MYTHOS), mutableListOf())
        val (after, _) = start.play(ChooseNewInvestigator(0, TestGames.KATE), engine)
        after.investigator(0).gateTrophies shouldContainExactly listOf(gate)
    }

    @Test
    fun `a devoured seat's trophies count toward victory`() {
        val devoured = investigator().copy(devoured = true, gateTrophies = listOf(otherGate))
        atGate(closer(), devoured, board = oneGate).close().first.outcome shouldBe
            Outcome.Victory(VictoryKind.CLOSE_GATES)
    }
}
