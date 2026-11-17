package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.content.DimensionSymbol
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.MonsterDieRolled
import org.klavertje4.arkham.engine.event.MonsterMoved
import org.klavertje4.arkham.engine.event.ResourcesLost
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.MythosState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

class MonsterMovementTest {

    private val trainStation = AreaId("train-station")
    private val woods = AreaId("woods")
    private val northside = AreaId("northside-street")
    private val downtown = AreaId("downtown-street")
    private val merchantDistrict = AreaId("merchant-district-street")
    private val uptown = AreaId("uptown-street")
    private val elsewhere = AreaId("yuggoth-1") // an Other World: not in Arkham

    private val cultist = MonsterMarkerId("cultist-1") // crescent, normal
    private val darkYoung = MonsterMarkerId("dark-young-1") // hexagon, stationary
    private val shoggoth = MonsterMarkerId("shoggoth-1") // diamond, fast
    private val byakhee = MonsterMarkerId("byakhee-1") // circle, flying
    private val hound = MonsterMarkerId("hound-of-tindalos-1") // square, unique
    private val chthonian = MonsterMarkerId("chthonian-1") // triangle, unique

    /** Moves the monsters for a Mythos card with these movement boxes, then runs on to Upkeep. */
    private fun move(
        monsters: Map<MonsterMarkerId, AreaId>,
        investigators: List<InvestigatorState> = listOf(investigator(position = elsewhere)),
        black: Set<DimensionSymbol> = emptySet(),
        white: Set<DimensionSymbol> = emptySet(),
        environment: MythosCardId? = null,
        seed: Long = 1L,
    ): Pair<GameState, List<Event>> {
        val start = TestGames.state(seed = seed, investigators = investigators, phase = Phase.MYTHOS, board = BoardState(monsters = monsters))
            .copy(mythos = MythosState(environment = environment))
            .push(MonsterMovementFrame(black, white))
        val events = mutableListOf<Event>()
        return engine.run(start, events) to events
    }

    private fun List<Event>.moves() = filterIsInstance<MonsterMoved>()

    @Test
    fun `a normal monster follows the arrow of its box's colour`() {
        move(mapOf(cultist to northside), black = setOf(DimensionSymbol.CRESCENT)).first.board.monsters[cultist] shouldBe merchantDistrict
        move(mapOf(cultist to northside), white = setOf(DimensionSymbol.CRESCENT)).first.board.monsters[cultist] shouldBe downtown
    }

    @Test
    fun `a monster whose symbol isn't listed stays put`() {
        val (state, events) = move(mapOf(cultist to northside), black = setOf(DimensionSymbol.CIRCLE))
        state.board.monsters[cultist] shouldBe northside
        events.moves().shouldBeEmpty()
    }

    @Test
    fun `a monster sharing its area with an investigator stays put`() {
        val (state, _) = move(
            mapOf(cultist to northside),
            investigators = listOf(investigator(position = northside)),
            black = setOf(DimensionSymbol.CRESCENT),
        )
        state.board.monsters[cultist] shouldBe northside
    }

    @Test
    fun `a stationary monster never moves`() {
        val (state, _) = move(mapOf(darkYoung to woods), black = setOf(DimensionSymbol.HEXAGON))
        state.board.monsters[darkYoung] shouldBe woods
    }

    @Test
    fun `a fast monster moves twice`() {
        val (state, events) = move(mapOf(shoggoth to trainStation), black = setOf(DimensionSymbol.DIAMOND))
        events.moves() shouldContainExactly listOf(
            MonsterMoved(shoggoth, trainStation, northside),
            MonsterMoved(shoggoth, northside, merchantDistrict),
        )
        state.board.monsters[shoggoth] shouldBe merchantDistrict
        state.phase shouldBe Phase.UPKEEP
        state.awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    @Test
    fun `a fast monster stops on reaching an investigator`() {
        val (state, _) = move(
            mapOf(shoggoth to trainStation),
            investigators = listOf(investigator(position = northside)),
            black = setOf(DimensionSymbol.DIAMOND),
        )
        state.board.monsters[shoggoth] shouldBe northside
    }

    @Test
    fun `under Icy Conditions a fast monster moves like a normal one`() {
        val (state, _) = move(mapOf(shoggoth to trainStation), black = setOf(DimensionSymbol.DIAMOND), environment = MythosAbilities.ICY_CONDITIONS)
        state.board.monsters[shoggoth] shouldBe northside
    }

    @Test
    fun `a flying monster swoops on an investigator in an adjacent street`() {
        val (state, _) = move(
            mapOf(byakhee to northside),
            investigators = listOf(investigator(position = downtown)),
            black = setOf(DimensionSymbol.CIRCLE),
        )
        state.board.monsters[byakhee] shouldBe downtown
    }

    @Test
    fun `a flying monster with no one to swoop on flies up to the Sky`() {
        val (state, _) = move(mapOf(byakhee to woods), white = setOf(DimensionSymbol.CIRCLE))
        state.board.monsters[byakhee] shouldBe content.board.sky
    }

    @Test
    fun `from the Sky a flying monster swoops on the street investigator with the lowest Sneak`() {
        val (state, _) = move(
            mapOf(byakhee to content.board.sky),
            investigators = listOf(investigator(skill = 3, position = downtown), investigator(skill = 1, position = uptown)),
            black = setOf(DimensionSymbol.CIRCLE),
        )
        state.board.monsters[byakhee] shouldBe uptown
    }

    @Test
    fun `a flying monster in the Sky stays there if no investigator is in a street`() {
        val (state, events) = move(
            mapOf(byakhee to content.board.sky),
            investigators = listOf(investigator(position = trainStation)),
            black = setOf(DimensionSymbol.CIRCLE),
        )
        state.board.monsters[byakhee] shouldBe content.board.sky
        events.moves().shouldBeEmpty()
    }

    @Test
    fun `the first player breaks a tie between equally sneaky investigators`() {
        val (state, _) = move(
            mapOf(byakhee to content.board.sky),
            investigators = listOf(investigator(position = downtown), investigator(position = uptown)),
            black = setOf(DimensionSymbol.CIRCLE),
        )
        state.awaiting shouldBe ChooseAreaPrompt(0, ChooseAreaReason.MONSTER_DESTINATION, setOf(downtown, uptown))
        engine.apply(state, ChooseArea(0, northside)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()

        val (after, events) = state.play(ChooseArea(0, uptown))
        events.moves() shouldContainExactly listOf(MonsterMoved(byakhee, content.board.sky, uptown))
        after.board.monsters[byakhee] shouldBe uptown
        after.phase shouldBe Phase.UPKEEP
    }

    @Test
    fun `a Hound of Tindalos jumps to the nearest investigator in a location`() {
        val (state, events) = move(
            mapOf(hound to merchantDistrict),
            investigators = listOf(investigator(position = woods), investigator(position = trainStation), investigator(position = northside)),
            black = setOf(DimensionSymbol.SQUARE),
        )
        // the Train Station is 2 steps away, the Woods 3; Northside is a street
        events.moves() shouldContainExactly listOf(MonsterMoved(hound, merchantDistrict, trainStation))
        state.board.monsters[hound] shouldBe trainStation
    }

    @Test
    fun `a Chthonian rolls a die, and on 4-6 everyone in Arkham loses 1 Stamina`() {
        val outcomes = mutableSetOf<Boolean>()
        for (seed in 1L..20L) {
            val (state, events) = move(
                mapOf(chthonian to woods),
                investigators = listOf(investigator(position = trainStation), investigator(position = elsewhere)),
                white = setOf(DimensionSymbol.TRIANGLE),
                seed = seed,
            )
            val die = events.filterIsInstance<MonsterDieRolled>().single().die
            val hit = die >= 4
            outcomes += hit
            events.filterIsInstance<ResourcesLost>() shouldContainExactly if (hit) listOf(ResourcesLost(0, 0, 0, 0, 1)) else emptyList()
            state.investigator(0).stamina shouldBe if (hit) 4 else 5
            state.investigator(1).stamina shouldBe 5
            state.board.monsters[chthonian] shouldBe woods
        }
        outcomes shouldBe setOf(true, false)
    }
}
