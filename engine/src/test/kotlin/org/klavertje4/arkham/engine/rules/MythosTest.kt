package org.klavertje4.arkham.engine.rules

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.klavertje4.arkham.engine.Engine
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.JOE
import org.klavertje4.arkham.engine.TestGames.KATE
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.TestGames.engineWith
import org.klavertje4.arkham.engine.TestGames.investigator
import org.klavertje4.arkham.engine.TestGames.mythosCard
import org.klavertje4.arkham.engine.TestGames.play
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.ChooseInvestigator
import org.klavertje4.arkham.engine.command.ChooseNoInvestigator
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.content.MythosCard
import org.klavertje4.arkham.engine.content.MythosType
import org.klavertje4.arkham.engine.event.AncientOneAwakened
import org.klavertje4.arkham.engine.event.ClueTokenPlaced
import org.klavertje4.arkham.engine.event.CluesDiscarded
import org.klavertje4.arkham.engine.event.CluesPickedUp
import org.klavertje4.arkham.engine.event.DoomAdvanced
import org.klavertje4.arkham.engine.event.DrawnThroughGate
import org.klavertje4.arkham.engine.event.EnvironmentEnteredPlay
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.GateBlocked
import org.klavertje4.arkham.engine.event.GateOpened
import org.klavertje4.arkham.engine.event.HeadlineResolved
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.LocationClosed
import org.klavertje4.arkham.engine.event.MonsterAppeared
import org.klavertje4.arkham.engine.event.MonsterMoved
import org.klavertje4.arkham.engine.event.MonsterSurge
import org.klavertje4.arkham.engine.event.MonstersReturnedToCup
import org.klavertje4.arkham.engine.event.MythosCardDiscarded
import org.klavertje4.arkham.engine.event.MythosCardDrawn
import org.klavertje4.arkham.engine.event.MythosDeckReshuffled
import org.klavertje4.arkham.engine.event.NoGateOpened
import org.klavertje4.arkham.engine.event.OutskirtsCleared
import org.klavertje4.arkham.engine.event.RumorEnteredPlay
import org.klavertje4.arkham.engine.event.TerrorRose
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.AwakenReason
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.MonsterId
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.MythosState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.ChooseInvestigatorPrompt
import org.klavertje4.arkham.engine.prompt.ChooseInvestigatorReason
import org.klavertje4.arkham.engine.prompt.MovePrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt
import org.junit.jupiter.api.Test

class MythosTest {

    private val woods = AreaId("woods")
    private val graveyard = AreaId("graveyard")
    private val blackCave = AreaId("black-cave")
    private val trainStation = AreaId("train-station")
    private val northside = AreaId("northside-street")
    private val generalStore = AreaId("general-store")
    private val rivertown = AreaId("rivertown-street")

    private val yuggothGate = GateMarkerId("yuggoth-1")
    private val abyssGate = GateMarkerId("abyss-1")
    private val cultist = MonsterMarkerId("cultist-1")

    /** The card most tests draw: a gate at the Woods, a clue at the Graveyard, no monster movement. */
    private val card = mythosCard("test-card", gate = woods, clue = graveyard)

    /** [n] monster markers for filling the board; [card] moves none of them. */
    private fun fillers(n: Int): List<MonsterMarkerId> =
        listOf("ghoul", "zombie", "ghost", "dark-young")
            .flatMap { kind -> (1..3).map { MonsterMarkerId("$kind-$it") } }
            .take(n)
            .also { require(it.size == n) }

    private fun start(
        investigators: List<InvestigatorState> = List(3) { investigator(position = trainStation) },
        board: BoardState = BoardState(),
    ): GameState = TestGames.state(investigators = investigators, phase = Phase.OTHER_WORLD_ENCOUNTERS, board = board)
        .copy(gateStack = listOf(yuggothGate, abyssGate), monsterCup = listOf(cultist))

    private data class Run(val state: GameState, val events: List<Event>, val engine: Engine)

    /** Runs from the end of the Other World encounters through the Mythos phase, drawing [cards] in order. */
    private fun mythos(start: GameState, vararg cards: MythosCard = arrayOf(card)): Run {
        val engine = engineWith(*cards)
        val events = mutableListOf<Event>()
        val state = start.copy(mythos = start.mythos.copy(drawPile = cards.map { it.id }))
        return Run(engine.run(state, events), events, engine)
    }

    private fun GameState.mythosIsOver() {
        phase shouldBe Phase.UPKEEP
        turn shouldBe 2
        awaiting.shouldBeInstanceOf<SliderPrompt>()
    }

    // --- gates -----------------------------------------------------------------------------------

    @Test
    fun `a gate opens, adds doom, discards clues, draws investigators through and lets a monster out`() {
        val start = start(
            investigators = listOf(investigator(position = woods), investigator(position = trainStation)),
            board = BoardState(clues = mapOf(woods to 2)),
        )
        val (state, events) = mythos(start)

        state.doom shouldBe 1
        state.board.gates shouldBe mapOf(woods to yuggothGate)
        state.gateStack shouldBe listOf(abyssGate)
        state.board.cluesAt(woods) shouldBe 0
        state.investigator(0).position shouldBe AreaId("yuggoth-1")
        state.investigator(0).delayed shouldBe true
        state.investigator(1).position shouldBe trainStation
        state.board.monsters shouldBe mapOf(cultist to woods)
        state.monsterCup.shouldBeEmpty()
        state.mythos.discard shouldBe listOf(card.id)
        state.mythosIsOver()

        events.filter { it is DoomAdvanced || it is GateOpened || it is CluesDiscarded || it is DrawnThroughGate || it is MonsterAppeared } shouldContainExactly listOf(
            DoomAdvanced(1, 10),
            GateOpened(woods, yuggothGate, content.gateMarker(yuggothGate).otherWorld),
            CluesDiscarded(woods, 2),
            DrawnThroughGate(0, woods, AreaId("yuggoth-1")),
            MonsterAppeared(cultist, MonsterId("cultist"), woods),
        )
    }

    @Test
    fun `an elder sign stops the gate`() {
        val (state, events) = mythos(start(board = BoardState(elderSigns = setOf(woods))))
        state.doom shouldBe 0
        state.board.gates shouldBe emptyMap()
        events.filterIsInstance<NoGateOpened>() shouldContainExactly listOf(NoGateOpened(woods, GateBlocked.ELDER_SIGN))
        state.mythosIsOver()
    }

    @Test
    fun `no gate can open in Kate Winthrop's location`() {
        val kate = investigator(position = woods, ability = AbilityId.SCIENCE)
        val (state, events) = mythos(start(investigators = listOf(kate)))
        state.doom shouldBe 0
        state.board.gates shouldBe emptyMap()
        state.investigator(0).position shouldBe woods
        events.filterIsInstance<NoGateOpened>() shouldContainExactly listOf(NoGateOpened(woods, GateBlocked.SCIENCE))
    }

    // --- monster surge ---------------------------------------------------------------------------

    private val twoGates = BoardState(gates = mapOf(woods to yuggothGate, graveyard to abyssGate))

    @Test
    fun `a gate opening on an open gate is a monster surge, split as evenly as possible`() {
        val start = start(investigators = List(2) { investigator(position = trainStation) }, board = twoGates)
            .copy(gateStack = emptyList(), monsterCup = listOf(cultist, MonsterMarkerId("cultist-2")))
        val (state, events) = mythos(start, mythosCard("surge", gate = woods, clue = blackCave))

        events.filterIsInstance<MonsterSurge>() shouldContainExactly listOf(MonsterSurge(woods, 2))
        state.doom shouldBe 0
        state.board.monsters.values.groupingBy { it }.eachCount() shouldBe mapOf(woods to 1, graveyard to 1)
        state.mythosIsOver()
    }

    @Test
    fun `the first player picks which gates get the monsters that don't split evenly`() {
        // 3 players, 2 gates: 3 monsters, one extra
        val start = start(board = twoGates)
            .copy(monsterCup = (1..3).map { MonsterMarkerId("cultist-$it") })
        val run = mythos(start, mythosCard("surge", gate = woods, clue = blackCave))
        run.state.awaiting shouldBe ChooseAreaPrompt(0, ChooseAreaReason.SURGE_EXTRA_MONSTER, setOf(woods, graveyard))

        run.engine.apply(run.state, ChooseArea(0, trainStation)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
        val (state, _) = run.state.play(ChooseArea(0, graveyard), run.engine)
        state.board.monsters.values.groupingBy { it }.eachCount() shouldBe mapOf(woods to 1, graveyard to 2)
        state.mythosIsOver()
    }

    @Test
    fun `surge monsters can't appear in Kate Winthrop's location`() {
        val kate = investigator(position = graveyard, ability = AbilityId.SCIENCE)
        val start = start(investigators = listOf(kate, investigator(position = trainStation)), board = twoGates)
            .copy(monsterCup = listOf(cultist, MonsterMarkerId("cultist-2")))
        val (state, _) = mythos(start, mythosCard("surge", gate = woods, clue = blackCave))
        state.board.monsters.values.toSet() shouldBe setOf(woods)
        state.board.monsters.size shouldBe 2
    }

    // --- monster limit, Outskirts, terror --------------------------------------------------------

    @Test
    fun `over the monster limit a new monster goes to the Outskirts`() {
        // 1 player: limit 4
        val inArkham = fillers(4).associateWith { northside }
        val (state, events) = mythos(start(investigators = listOf(investigator(position = trainStation)), board = BoardState(monsters = inArkham)))
        events.filterIsInstance<MonsterAppeared>() shouldContainExactly listOf(MonsterAppeared(cultist, MonsterId("cultist"), content.board.outskirts))
        state.board.monsters[cultist] shouldBe content.board.outskirts
    }

    @Test
    fun `an overfull Outskirts returns to the cup and raises the terror level`() {
        // 1 player: limit 4, Outskirts hold 7
        val all = fillers(11)
        val board = BoardState(monsters = all.take(4).associateWith { northside } + all.drop(4).associateWith { content.board.outskirts })
        val (state, events) = mythos(start(investigators = listOf(investigator(position = trainStation)), board = board))

        val cleared = (all.drop(4) + cultist).sortedBy { it.value }
        events.filterIsInstance<OutskirtsCleared>() shouldContainExactly listOf(OutskirtsCleared(cleared))
        events.filterIsInstance<TerrorRose>() shouldContainExactly listOf(TerrorRose(1))
        state.terror shouldBe 1
        state.monsterCup.toSet() shouldBe cleared.toSet()
        state.board.monsters.keys shouldBe all.take(4).toSet()
    }

    private fun ctx(events: MutableList<Event>) = RuleContext(content, events)

    @Test
    fun `terror 3 closes the General Store and moves everyone out to the street`() {
        val events = mutableListOf<Event>()
        val state = TestGames.state(investigators = listOf(investigator(position = generalStore)))
            .copy(terror = 2, board = BoardState(monsters = mapOf(cultist to generalStore)))
            .raiseTerror(ctx(events))

        state.terror shouldBe 3
        state.board.closed shouldBe setOf(generalStore)
        state.investigator(0).position shouldBe rivertown
        state.board.monsters[cultist] shouldBe rivertown
        events shouldContainExactly listOf(
            TerrorRose(3),
            LocationClosed(generalStore),
            InvestigatorMoved(0, generalStore, rivertown),
            MonsterMoved(cultist, generalStore, rivertown),
        )
    }

    @Test
    fun `at terror 10 the monster limit is gone and more terror adds doom instead`() {
        val events = mutableListOf<Event>()
        val start = TestGames.state().copy(terror = 10)
        start.monsterLimit shouldBe null
        val state = start.raiseTerror(ctx(events))
        state.terror shouldBe 10
        state.doom shouldBe 1
        events shouldContainExactly listOf(DoomAdvanced(1, 10))
    }

    // --- awakening -------------------------------------------------------------------------------

    private fun GameState.awokeBecause(reason: AwakenReason, events: List<Event>) {
        phase shouldBe Phase.FINAL_BATTLE
        doom shouldBe 10
        stack.first().shouldBeInstanceOf<FinalBattleFrame>()
        events.filterIsInstance<AncientOneAwakened>() shouldContainExactly listOf(AncientOneAwakened(AncientOneId.YIG, reason, 10))
    }

    @Test
    fun `the last doom token awakens the Ancient One and ends the Mythos phase`() {
        val (state, events) = mythos(start().copy(doom = 9))
        state.awokeBecause(AwakenReason.DOOM_TRACK_FULL, events)
        events.filterIsInstance<ClueTokenPlaced>().shouldBeEmpty()
    }

    @Test
    fun `too many open gates awaken the Ancient One`() {
        // 1–2 players: 8 gates
        val locations = content.board.unstableLocations.map { it.id }.filterNot { it == woods }.take(7)
        val markers = content.gateMarkers.keys.filterNot { it == yuggothGate }.take(7)
        val board = BoardState(gates = locations.zip(markers).toMap())
        val (state, events) = mythos(start(investigators = List(2) { investigator(position = trainStation) }, board = board))
        state.awokeBecause(AwakenReason.TOO_MANY_GATES, events)
    }

    @Test
    fun `a gate with no gate markers left awakens the Ancient One, after the doom token`() {
        val (state, events) = mythos(start().copy(gateStack = emptyList()))
        state.awokeBecause(AwakenReason.NO_GATE_MARKERS, events)
        events.filterIsInstance<DoomAdvanced>() shouldContainExactly listOf(DoomAdvanced(1, 10))
    }

    @Test
    fun `the doom token comes before the gate marker, so a full track is the reason to awaken`() {
        val (state, events) = mythos(start().copy(doom = 9, gateStack = emptyList()))
        state.awokeBecause(AwakenReason.DOOM_TRACK_FULL, events)
    }

    @Test
    fun `a monster from an empty cup awakens the Ancient One`() {
        val (state, events) = mythos(start().copy(monsterCup = emptyList()))
        state.awokeBecause(AwakenReason.MONSTER_CUP_EMPTY, events)
    }

    @Test
    fun `at terror 10, twice the normal monster limit in Arkham awakens the Ancient One`() {
        // 1 player: normal limit 4, so 8 monsters
        val all = fillers(7)
        val board = BoardState(monsters = all.associateWith { northside })
        val (state, events) = mythos(start(investigators = listOf(investigator(position = trainStation)), board = board).copy(terror = 10))
        state.awokeBecause(AwakenReason.TOO_MANY_MONSTERS, events)
    }

    // --- clue token ------------------------------------------------------------------------------

    @Test
    fun `the clue token is placed, and an investigator there may take it`() {
        val start = start(investigators = listOf(investigator(position = trainStation), investigator(position = graveyard, clues = 1)))
        val run = mythos(start)
        run.events.filterIsInstance<ClueTokenPlaced>() shouldContainExactly listOf(ClueTokenPlaced(graveyard))
        run.state.awaiting shouldBe ChooseInvestigatorPrompt(1, ChooseInvestigatorReason.TAKE_CLUE, setOf(1), mayDecline = true)

        val (state, events) = run.state.play(ChooseInvestigator(1, 1), run.engine)
        events.filterIsInstance<CluesPickedUp>() shouldContainExactly listOf(CluesPickedUp(1, graveyard, 1))
        state.investigator(1).clues shouldBe 2
        state.board.cluesAt(graveyard) shouldBe 0
        state.mythosIsOver()
    }

    @Test
    fun `an investigator may leave the clue token where it is`() {
        val run = mythos(start(investigators = listOf(investigator(position = graveyard))))
        val (state, events) = run.state.play(ChooseNoInvestigator(0), run.engine)
        events.filterIsInstance<CluesPickedUp>().shouldBeEmpty()
        state.investigator(0).clues shouldBe 0
        state.board.cluesAt(graveyard) shouldBe 1
        state.mythosIsOver()
    }

    @Test
    fun `with several investigators there, the first player picks who takes the clue`() {
        val start = start(investigators = listOf(investigator(position = trainStation), investigator(position = graveyard), investigator(position = graveyard)))
        val run = mythos(start)
        run.state.awaiting shouldBe ChooseInvestigatorPrompt(0, ChooseInvestigatorReason.TAKE_CLUE, setOf(1, 2), mayDecline = true)

        run.engine.apply(run.state, ChooseInvestigator(0, 0)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
        run.engine.apply(run.state, ChooseInvestigator(1, 1)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
        val (state, _) = run.state.play(ChooseInvestigator(0, 2), run.engine)
        state.investigator(2).clues shouldBe 1
        state.investigator(1).clues shouldBe 0
        state.mythosIsOver()
    }

    @Test
    fun `no clue token goes where a gate is open`() {
        val (state, events) = mythos(start(board = BoardState(gates = mapOf(graveyard to abyssGate))))
        events.filterIsInstance<ClueTokenPlaced>().shouldBeEmpty()
        state.board.cluesAt(graveyard) shouldBe 0
    }

    // --- card abilities and the deck -------------------------------------------------------------

    @Test
    fun `a new Environment replaces the one in play`() {
        val old = mythosCard("old-weather", MythosType.ENVIRONMENT)
        val new = mythosCard("new-weather", MythosType.ENVIRONMENT)
        val start = start().copy(mythos = MythosState(environment = old.id))
        val engine = engineWith(old, new)
        val events = mutableListOf<Event>()
        val state = engine.run(start.copy(mythos = start.mythos.copy(drawPile = listOf(new.id))), events)

        events.filterIsInstance<EnvironmentEnteredPlay>() shouldContainExactly listOf(EnvironmentEnteredPlay(new.id, old.id))
        state.mythos.environment shouldBe new.id
        state.mythos.discard shouldBe listOf(old.id)
    }

    @Test
    fun `a Rumor comes into play, but not while another one is`() {
        val first = mythosCard("first-rumor", MythosType.RUMOR)
        val (state, events) = mythos(start(), first)
        events.filterIsInstance<RumorEnteredPlay>() shouldContainExactly listOf(RumorEnteredPlay(first.id))
        state.mythos.rumor shouldBe first.id

        val second = mythosCard("second-rumor", MythosType.RUMOR, gate = graveyard, clue = blackCave)
        val engine = engineWith(first, second)
        val more = mutableListOf<Event>()
        val after = engine.run(
            start().copy(mythos = MythosState(drawPile = listOf(second.id), rumor = first.id)),
            more,
        )
        more.filterIsInstance<MythosCardDiscarded>() shouldContainExactly listOf(MythosCardDiscarded(second.id))
        after.mythos.rumor shouldBe first.id
        after.mythos.discard shouldBe listOf(second.id)
    }

    @Test
    fun `an empty draw pile is reshuffled from the discards`() {
        val engine = engineWith(card)
        val events = mutableListOf<Event>()
        val state = engine.run(start().copy(mythos = MythosState(discard = listOf(card.id))), events)
        events.filter { it is MythosDeckReshuffled || it is MythosCardDrawn } shouldContainExactly listOf(
            MythosDeckReshuffled(1),
            MythosCardDrawn(card.id),
        )
        state.mythos.discard shouldBe listOf(card.id)
    }

    @Test
    fun `Big Storm Sweeps Arkham returns the monsters in the Sky and the Outskirts to the cup`() {
        val bigStorm = content.mythosCard(MythosAbilities.BIG_STORM)
        val inSky = MonsterMarkerId("byakhee-1")
        val inOutskirts = MonsterMarkerId("cultist-2")
        val inStreet = MonsterMarkerId("zombie-1")
        val board = BoardState(monsters = mapOf(inSky to content.board.sky, inOutskirts to content.board.outskirts, inStreet to northside))
        val start = start(board = board).copy(monsterCup = listOf(MonsterMarkerId("witch-1")))

        val events = mutableListOf<Event>()
        val state = engine.run(start.copy(mythos = MythosState(drawPile = listOf(bigStorm.id))), events)
        events.filterIsInstance<MonstersReturnedToCup>() shouldContainExactly listOf(MonstersReturnedToCup(listOf(inSky, inOutskirts)))
        events.filterIsInstance<HeadlineResolved>() shouldContainExactly listOf(HeadlineResolved(bigStorm.id))
        state.board.monsters.keys shouldBe setOf(inStreet, MonsterMarkerId("witch-1"))
        state.monsterCup shouldBe listOf(inSky, inOutskirts)
    }

    @Test
    fun `Feds Raid Arkham returns the monsters in the streets to the cup`() {
        val feds = content.mythosCard(MythosAbilities.FEDS_RAID)
        // ghouls: not in the card's movement boxes
        val inStreet = MonsterMarkerId("ghoul-1")
        val inLocation = MonsterMarkerId("ghoul-2")
        val board = BoardState(monsters = mapOf(inStreet to northside, inLocation to trainStation))
        val start = start(investigators = listOf(investigator(position = AreaId("yuggoth-1"))), board = board)
            .copy(monsterCup = listOf(MonsterMarkerId("gug-1")))

        val events = mutableListOf<Event>()
        val state = engine.run(start.copy(mythos = MythosState(drawPile = listOf(feds.id))), events)
        events.filterIsInstance<MonstersReturnedToCup>() shouldContainExactly listOf(MonstersReturnedToCup(listOf(inStreet)))
        state.board.monsters[inLocation] shouldBe trainStation
    }

    @Test
    fun `Icy Conditions costs investigators a movement point`() {
        val icy = TestGames.state(investigators = listOf(investigator(skill = 3, position = trainStation)), phase = Phase.UPKEEP)
            .copy(mythos = MythosState(environment = MythosAbilities.ICY_CONDITIONS))
        engine.run(icy, mutableListOf()).awaiting.shouldBeInstanceOf<MovePrompt>().pointsLeft shouldBe 2
    }

    // --- setup -----------------------------------------------------------------------------------

    @Test
    fun `setup resolves a first Mythos card after the sliders, skipping Rumors`() {
        val rumor = mythosCard("setup-rumor", MythosType.RUMOR)
        val headline = mythosCard("setup-headline", gate = AreaId("the-unnamable"), clue = blackCave)
        val setupEngine = Engine(content.copy(mythosCards = listOf(rumor, headline).associateBy { it.id }))

        for (seed in 1L..4L) {
            var (state, events) = setupEngine.newGame(GameId("test"), seed, listOf(KATE, JOE))
            val all = events.toMutableList()
            state = setupEngine.run(state, all)
            for (seat in 0..1) {
                val (next, more) = state.play(SetSliders(seat, state.investigator(seat).sliders), setupEngine)
                state = next
                all += more
            }
            all.filterIsInstance<RumorEnteredPlay>().shouldBeEmpty()
            all.filterIsInstance<HeadlineResolved>() shouldContainExactly listOf(HeadlineResolved(headline.id))
            state.board.gates.keys shouldBe setOf(AreaId("the-unnamable"))
            state.doom shouldBe 1
            state.phase shouldBe Phase.UPKEEP
            state.turn shouldBe 1
        }
    }

    @Test
    fun `setup with nothing but Rumors left resolves no first card`() {
        val rumors = (1..2).map { mythosCard("setup-rumor-$it", MythosType.RUMOR) }
        val setupEngine = Engine(content.copy(mythosCards = rumors.associateBy { it.id }))

        var (state, events) = setupEngine.newGame(GameId("test"), 7L, listOf(KATE, JOE))
        val all = events.toMutableList()
        state = setupEngine.run(state, all)
        for (seat in 0..1) {
            val (next, more) = state.play(SetSliders(seat, state.investigator(seat).sliders), setupEngine)
            state = next
            all += more
        }
        all.filterIsInstance<MythosCardDiscarded>().map { it.card }.toSet() shouldBe rumors.map { it.id }.toSet()
        state.mythos.rumor shouldBe null
        state.board.gates.keys.shouldBeEmpty()
        state.phase shouldBe Phase.UPKEEP
    }

    @Test
    fun `the same seed sets up the same game`() {
        val a = engine.newGame(GameId("test"), 42L, listOf(KATE, JOE))
        val b = engine.newGame(GameId("test"), 42L, listOf(KATE, JOE))
        a shouldBe b
        a.first.gateStack.size shouldBe 16
        a.first.mythos.drawPile.size shouldBe content.mythosCards.size
    }
}
