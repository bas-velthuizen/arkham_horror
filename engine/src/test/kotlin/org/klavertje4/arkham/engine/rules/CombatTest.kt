package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.flatTrack
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.EndMovement
import org.klavertje4.arkham.engine.command.Evade
import org.klavertje4.arkham.engine.command.Fight
import org.klavertje4.arkham.engine.command.MoveTo
import org.klavertje4.arkham.engine.event.CheckResolved
import org.klavertje4.arkham.engine.event.CombatStarted
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.Fate
import org.klavertje4.arkham.engine.event.InvestigatorFateMet
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.LocationEncounterDrawn
import org.klavertje4.arkham.engine.event.MonsterDefeated
import org.klavertje4.arkham.engine.event.MonsterEvaded
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SkillSheet
import org.klavertje4.arkham.engine.prompt.FightOrEvadePrompt
import org.klavertje4.arkham.engine.prompt.MovePrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt

/**
 * Evading and fighting monsters met during Arkham movement. Checks are made
 * certain with 20 dice (pass) or 0 dice (fail). Fights happen in streets, so no
 * Arkham encounter follows.
 */
class CombatTest {

    private val northside = AreaId("northside-street")
    private val trainStation = AreaId("train-station")

    private val cultist = MonsterMarkerId("cultist-1")         // awareness -3, no horror, combat +1/1, toughness 1
    private val cultist2 = MonsterMarkerId("cultist-2")
    private val zombie = MonsterMarkerId("zombie-1")           // awareness +1, horror -1/1, combat -1/2, toughness 1
    private val ghoul = MonsterMarkerId("ghoul-1")             // Ambush; awareness -3, horror 0/1, combat -1/1
    private val haunter = MonsterMarkerId("haunter-of-the-dark-1") // Endless; horror -2/2, combat -2/2, toughness 2
    private val dhole = MonsterMarkerId("dhole-1")             // Nightmarish 1, Overwhelming 1; toughness 3

    private val certain = 20
    private val hopeless = 0

    /** Runs into Movement for one investigator in Northside with these monsters around. */
    private fun movement(
        monsters: Map<MonsterMarkerId, AreaId>,
        sneak: Int = certain,
        fight: Int = certain,
        will: Int = certain,
        stamina: Int = 5,
        sanity: Int = 5,
        delayed: Boolean = false,
    ): GameState {
        val investigator = investigator(skill = 3, position = northside).copy(
            sheet = SkillSheet(flatTrack(3, sneak), flatTrack(fight, will), flatTrack(3)),
            stamina = stamina,
            sanity = sanity,
            delayed = delayed,
        )
        val start = TestGames.state(investigators = listOf(investigator), phase = Phase.UPKEEP, board = BoardState(monsters = monsters))
        return engine.run(start, mutableListOf())
    }

    private fun GameState.prompt() = awaiting.shouldBeInstanceOf<FightOrEvadePrompt>()

    private fun GameState.movementIsOver() {
        phase shouldBe Phase.UPKEEP
        awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    private fun List<Event>.checks() = filterIsInstance<CheckResolved>().map { it.kind to it.passed }

    @Test
    fun `leaving an area with a monster means evading it, then moving on`() {
        val state = movement(mapOf(cultist to northside)).play(MoveTo(0, trainStation)).first
        state.prompt() shouldBe FightOrEvadePrompt(0, cultist, inCombat = false, canFlee = true)

        val (after, events) = state.play(Evade(0))
        events.filterIsInstance<MonsterEvaded>() shouldContainExactly listOf(MonsterEvaded(0, cultist))
        events.filterIsInstance<InvestigatorMoved>() shouldContainExactly listOf(InvestigatorMoved(0, northside, trainStation))
        after.awaiting.shouldBeInstanceOf<MovePrompt>().pointsLeft shouldBe 2
        after.board.monsters shouldBe mapOf(cultist to northside)
    }

    @Test
    fun `a delayed investigator stands up and still meets the monsters there`() {
        val state = movement(mapOf(cultist to northside), delayed = true)
        state.investigator(0).delayed shouldBe false
        state.prompt() shouldBe FightOrEvadePrompt(0, cultist, inCombat = false, canFlee = true)

        val after = state.play(Evade(0)).first
        after.investigator(0).position shouldBe northside
        after.movementIsOver()
    }

    @Test
    fun `an investigator devoured while moving picks up no clues`() {
        val board = BoardState(monsters = mapOf(cultist to northside), clues = mapOf(northside to 1))
        val doomed = investigator(position = northside).copy(
            sheet = SkillSheet(flatTrack(3, hopeless), flatTrack(3), flatTrack(3)),
            stamina = 1,
            sanity = 0,
        )
        // a second investigator keeps the game going
        val start = TestGames.state(investigators = listOf(doomed, investigator()), board = board)
        val (after, _) = engine.run(start, mutableListOf()).play(EndMovement(0)).first.play(Evade(0))

        after.investigator(0).devoured shouldBe true
        after.investigator(0).clues shouldBe 0
        after.board.clues shouldBe mapOf(northside to 1)
    }

    @Test
    fun `each monster in the area is met once`() {
        var state = movement(mapOf(cultist to northside, cultist2 to northside)).play(MoveTo(0, trainStation)).first
        state.prompt().monster shouldBe cultist
        state = state.play(Evade(0)).first
        state.prompt().monster shouldBe cultist2
        state = state.play(Evade(0)).first
        state.investigator(0).position shouldBe trainStation
    }

    @Test
    fun `a failed evade costs combat damage, starts combat and ends movement`() {
        val state = movement(mapOf(cultist to northside), sneak = hopeless).play(MoveTo(0, trainStation)).first
        val (inCombat, events) = state.play(Evade(0))
        inCombat.investigator(0).stamina shouldBe 1 // Yig's Cultists hit for 4
        events.filterIsInstance<CombatStarted>() shouldContainExactly listOf(CombatStarted(0, cultist))
        inCombat.prompt() shouldBe FightOrEvadePrompt(0, cultist, inCombat = true, canFlee = true)

        val (after, fightEvents) = inCombat.play(Fight(0))
        fightEvents.filterIsInstance<MonsterDefeated>() shouldContainExactly listOf(MonsterDefeated(0, cultist, trophy = true))
        after.investigator(0).monsterTrophies shouldContainExactly listOf(cultist)
        after.doom shouldBe 1 // Yig's Anger
        after.investigator(0).position shouldBe northside
        after.board.monsters shouldBe emptyMap()
        after.movementIsOver()
    }

    @Test
    fun `ending movement among monsters means meeting them, with a Horror check before combat`() {
        val ending = movement(mapOf(zombie to northside), will = hopeless).play(EndMovement(0)).first
        ending.prompt().inCombat shouldBe false
        val (inCombat, events) = ending.play(Fight(0))
        events.checks() shouldContainExactly listOf(CheckKind.HORROR to false)
        inCombat.investigator(0).sanity shouldBe 4
        inCombat.prompt().inCombat shouldBe true
    }

    @Test
    fun `a failed Combat check costs combat damage and combat goes on`() {
        val inCombat = movement(mapOf(zombie to northside), fight = hopeless).play(EndMovement(0)).first.play(Fight(0)).first
        val (after, events) = inCombat.play(Fight(0))
        events.checks() shouldContainExactly listOf(CheckKind.COMBAT to false)
        after.investigator(0).stamina shouldBe 3
        after.prompt().monster shouldBe zombie
    }

    @Test
    fun `fleeing ends combat and leaves the monster`() {
        val inCombat = movement(mapOf(zombie to northside)).play(EndMovement(0)).first.play(Fight(0)).first
        val (after, events) = inCombat.play(Evade(0))
        events.filterIsInstance<MonsterEvaded>() shouldContainExactly listOf(MonsterEvaded(0, zombie))
        after.board.monsters shouldBe mapOf(zombie to northside)
        after.movementIsOver()
    }

    @Test
    fun `an Ambush monster cannot be fled from`() {
        val inCombat = movement(mapOf(ghoul to northside)).play(EndMovement(0)).first.play(Fight(0)).first
        inCombat.prompt().canFlee shouldBe false
        engine.apply(inCombat, Evade(0)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
    }

    @Test
    fun `an Endless monster goes back to the cup instead of becoming a trophy`() {
        val (after, events) = movement(mapOf(haunter to northside)).play(EndMovement(0)).first.play(Fight(0)).first.play(Fight(0))
        events.filterIsInstance<MonsterDefeated>() shouldContainExactly listOf(MonsterDefeated(0, haunter, trophy = false))
        after.monsterCup shouldContainExactly listOf(haunter)
        after.investigator(0).monsterTrophies shouldBe emptyList()
    }

    @Test
    fun `passing the Horror check still costs Nightmarish, defeating still costs Overwhelming`() {
        val (after, _) = movement(mapOf(dhole to northside)).play(EndMovement(0)).first.play(Fight(0)).first.play(Fight(0))
        after.investigator(0).monsterTrophies shouldContainExactly listOf(dhole)
        after.investigator(0).sanity shouldBe 4
        after.investigator(0).stamina shouldBe 4
    }

    @Test
    fun `failing the Horror check costs only the horror damage, not Nightmarish too`() {
        val start = movement(mapOf(dhole to northside), will = hopeless)
        val (after, _) = start.play(EndMovement(0)).first.play(Fight(0))
        after.investigator(0).sanity shouldBe 1 // 5 minus the Dhole's horror damage of 4
    }

    @Test
    fun `fleeing after passing the Horror check still costs Nightmarish`() {
        val (after, _) = movement(mapOf(dhole to northside)).play(EndMovement(0)).first.play(Fight(0)).first.play(Evade(0))
        after.investigator(0).sanity shouldBe 4
        after.investigator(0).stamina shouldBe 5
        after.board.monsters shouldBe mapOf(dhole to northside)
    }

    @Test
    fun `knocked unconscious in combat, the investigator wakes in hospital and the monster stays`() {
        val inCombat = movement(mapOf(zombie to northside), fight = hopeless, stamina = 2).play(EndMovement(0)).first.play(Fight(0)).first
        val (after, events) = inCombat.play(Fight(0))
        events.filterIsInstance<InvestigatorFateMet>().single().fate shouldBe Fate.UNCONSCIOUS
        after.investigator(0).position shouldBe ST_MARYS_HOSPITAL
        after.board.monsters shouldBe mapOf(zombie to northside)
    }

    @Test
    fun `after meeting a fate the investigator has no Arkham encounter that turn`() {
        val inCombat = movement(mapOf(zombie to northside), fight = hopeless, stamina = 2).play(EndMovement(0)).first.play(Fight(0)).first
        val (after, events) = inCombat.play(Fight(0))
        after.investigator(0).position shouldBe ST_MARYS_HOSPITAL // a location, so an encounter would be due
        events.filterIsInstance<LocationEncounterDrawn>() shouldBe emptyList()
        after.movementIsOver()
        after.investigator(0).fateThisTurn shouldBe false // cleared by the next Upkeep
    }

    @Test
    fun `a fatal failed evade skips combat`() {
        val state = movement(mapOf(cultist to northside), sneak = hopeless, stamina = 1).play(MoveTo(0, trainStation)).first
        val (after, events) = state.play(Evade(0))
        events.filterIsInstance<CombatStarted>() shouldBe emptyList()
        events.filterIsInstance<InvestigatorFateMet>().single().fate shouldBe Fate.UNCONSCIOUS
        after.investigator(0).position shouldBe ST_MARYS_HOSPITAL
        after.movementIsOver()
    }

    @Test
    fun `a failed Horror check can be fatal`() {
        val ending = movement(mapOf(zombie to northside), will = hopeless, sanity = 1).play(EndMovement(0)).first
        val (after, events) = ending.play(Fight(0))
        events.filterIsInstance<InvestigatorFateMet>().single().fate shouldBe Fate.INSANE
        events.filterIsInstance<CombatStarted>().size shouldBe 1
        after.investigator(0).position shouldBe ARKHAM_ASYLUM
        after.board.monsters shouldBe mapOf(zombie to northside)
        after.movementIsOver()
    }

    @Test
    fun `a failed flee costs combat damage and combat goes on`() {
        val inCombat = movement(mapOf(zombie to northside), sneak = hopeless).play(EndMovement(0)).first.play(Fight(0)).first
        val (after, events) = inCombat.play(Evade(0))
        events.checks() shouldContainExactly listOf(CheckKind.EVADE to false)
        after.investigator(0).stamina shouldBe 3 // the Zombie hits for 2
        after.prompt() shouldBe FightOrEvadePrompt(0, zombie, inCombat = true, canFlee = true)
    }

    @Test
    fun `the next monster is met after a combat`() {
        val ending = movement(mapOf(cultist to northside, cultist2 to northside)).play(EndMovement(0)).first
        val after = ending.play(Fight(0)).first.play(Fight(0)).first
        after.investigator(0).monsterTrophies shouldContainExactly listOf(cultist)
        after.prompt() shouldBe FightOrEvadePrompt(0, cultist2, inCombat = false, canFlee = true)
    }

    @Test
    fun `Overwhelming can knock the investigator out after the monster is defeated`() {
        val (after, events) = movement(mapOf(dhole to northside), stamina = 1).play(EndMovement(0)).first.play(Fight(0)).first.play(Fight(0))
        events.filterIsInstance<InvestigatorFateMet>().single().fate shouldBe Fate.UNCONSCIOUS
        after.investigator(0).monsterTrophies shouldContainExactly listOf(dhole)
        after.board.monsters shouldBe emptyMap()
        after.movementIsOver()
    }
}
