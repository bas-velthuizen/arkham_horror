package org.klavertje4.arkham.engine

import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.content.Content
import org.klavertje4.arkham.engine.event.ClueTokenPlaced
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.FirstPlayerPassed
import org.klavertje4.arkham.engine.event.GameStarted
import org.klavertje4.arkham.engine.event.InvestigatorSetUp
import org.klavertje4.arkham.engine.event.PhaseAdvanced
import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.MythosState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.RngState
import org.klavertje4.arkham.engine.model.shuffled
import org.klavertje4.arkham.engine.rules.Interruption
import org.klavertje4.arkham.engine.rules.RuleContext
import org.klavertje4.arkham.engine.rules.spareInvestigators
import org.klavertje4.arkham.engine.rules.startingState
import org.klavertje4.arkham.engine.rules.topFrame
import org.klavertje4.arkham.engine.rules.withPhaseFrames

/** A [Command] that does not match what the engine is currently awaiting. */
class IllegalCommandException(message: String) : RuntimeException(message)

/**
 * The rules engine for one content set: a pure function
 * `(GameState, Command) → (Events, GameState)`. No Spring, no I/O, no
 * wall-clock, no unseeded randomness. Bound to the immutable [content] (board
 * graph, investigator sheets, …) the games it runs were created with.
 *
 * ### Loop (see `docs/02-architecture.md` §3.3)
 * - [run] auto-advances via [step] until a [org.klavertje4.arkham.engine.prompt.PendingPrompt]
 *   is required (`state.awaiting != null`) or the game ends ([Phase.GAME_OVER]).
 * - [step] performs exactly one automatic transition.
 * - [apply] validates a player [Command] against `state.awaiting`, emits events,
 *   then [run]s to the next decision point.
 *
 * While the resolution stack (`state.stack`) is non-empty, its top
 * [org.klavertje4.arkham.engine.rules.Frame] drives both [step] and [apply].
 * Each phase pushes its frame on entry, so an **empty stack means the current
 * phase is over** and [step] enters the next one (§3.6).
 *
 * ### Through milestone-1 step 7
 * Setup and all five turn phases have rules, and closing and sealing gates can win the game. When the Ancient One awakens the game enters
 * [Phase.FINAL_BATTLE], where it stops until the final battle exists (step 8).
 * [run] keeps a safety valve so a loop that never blocks fails loudly instead
 * of hanging.
 */
class Engine(val content: Content) {

    /**
     * Sets up a game (`docs/01-rules-and-entities.md` §3, setup): each seat's
     * investigator at their home with their sheet's Sanity, Stamina, money and
     * clues, and a clue token on every unstable location (except those an
     * investigator's sheet excludes). The monster cup holds every monster marker
     * (mask monsters only if the [ancientOne] calls for them); the gate markers,
     * the Mythos deck and the gate deck are shuffled.
     *
     * The game starts in [Phase.SETUP], where each seat places their sliders
     * freely and then the first player resolves the first Mythos card; seat 0
     * holds the First Player marker.
     *
     * Starting possessions arrive with the card decks.
     */
    fun newGame(
        id: GameId,
        seed: Long,
        investigators: List<InvestigatorId>,
        ancientOne: AncientOneId = AncientOneId.YIG,
    ): Pair<GameState, List<Event>> {
        require(investigators.size in 1..8) { "need 1..8 investigators, got ${investigators.size}" }
        require(investigators.toSet().size == investigators.size) { "investigators must be distinct: $investigators" }
        val events = mutableListOf<Event>()
        events += GameStarted(seed, investigators.size)

        val sheets = investigators.map(content::investigator)
        val states = sheets.mapIndexed { seat, sheet ->
            events += InvestigatorSetUp(seat, sheet.id, sheet.home, sheet.money, sheet.clues)
            startingState(sheet)
        }

        val noClue = sheets.mapNotNullTo(mutableSetOf()) { it.noSetupClueAt }
        val clueLocations = content.board.unstableLocations.map { it.id }.filterNot { it in noClue }
        clueLocations.forEach { events += ClueTokenPlaced(it) }

        val ancient = content.ancientOne(ancientOne)
        val cup = content.monsterMarkers.filterValues { !it.mask || ancient.maskMonsters }.keys.sortedBy { it.value }
        val (gateStack, rngAfterGates) = RngState.seeded(seed).shuffled(content.gateMarkers.keys.sortedBy { it.value })
        val (mythosDeck, rngAfterMythos) = rngAfterGates.shuffled(content.mythosCards.keys.sortedBy { it.value })
        val (gateDeck, rng) = rngAfterMythos.shuffled(content.gateCards.keys.sortedBy { it.value })

        val state = GameState(
            id = id,
            seed = seed,
            rng = rng,
            content = content.version,
            phase = Phase.SETUP,
            turn = 1,
            firstPlayerSeat = 0,
            activeSeat = 0,
            investigators = states,
            board = BoardState(clues = clueLocations.associateWith { 1 }),
            ancientOne = ancientOne,
            monsterCup = cup,
            gateStack = gateStack,
            mythos = MythosState(drawPile = mythosDeck),
            gateDeck = gateDeck,
            stack = emptyList(),
            awaiting = null,
            outcome = null,
        )
        return state.withPhaseFrames() to events
    }

    /**
     * Advances automatically until input is required or the game ends — or,
     * until step 8, the Ancient One awakens ([Phase.FINAL_BATTLE]).
     */
    fun run(state: GameState, sink: MutableList<Event>): GameState {
        var current = state
        var steps = 0
        while (current.awaiting == null && current.phase !in HALTING_PHASES) {
            check(steps++ < RUN_SAFETY_LIMIT) {
                "Engine.run exceeded $RUN_SAFETY_LIMIT steps without blocking or ending"
            }
            current = step(current, sink)
        }
        return current
    }

    /**
     * Exactly one automatic transition: the top frame's, if the resolution stack
     * is non-empty. Otherwise the current phase is over: enter the next one,
     * wrapping `MYTHOS → UPKEEP` with `turn++` and the First Player marker
     * passing one seat to the left.
     */
    fun step(state: GameState, sink: MutableList<Event>): GameState {
        requireContent(state)
        require(state.awaiting == null) { "cannot step while awaiting ${state.awaiting}" }
        state.topFrame?.let { frame -> return untilInterrupted { frame.step(state, RuleContext(content, sink)) } }
        return enterNextPhase(state, sink)
    }

    private fun requireContent(state: GameState) = require(state.content == content.version) {
        "game is bound to content ${state.content.value}, but this engine runs ${content.version.value}"
    }

    private fun enterNextPhase(state: GameState, sink: MutableList<Event>): GameState {
        val entered = when (state.phase) {
            Phase.SETUP -> {
                sink += PhaseAdvanced(from = Phase.SETUP, to = Phase.UPKEEP, turn = state.turn)
                state.copy(phase = Phase.UPKEEP, activeSeat = state.firstPlayerSeat)
            }
            Phase.MYTHOS -> {
                // A devoured seat with no replacement left is out for good and skips the marker.
                val outForGood = state.spareInvestigators(RuleContext(content, sink)).isEmpty()
                val nextFirstPlayer = (1..state.seatCount).map { (state.firstPlayerSeat + it) % state.seatCount }
                    .first { !outForGood || !state.investigator(it).devoured }
                val nextTurn = state.turn + 1
                sink += PhaseAdvanced(from = Phase.MYTHOS, to = Phase.UPKEEP, turn = nextTurn)
                sink += FirstPlayerPassed(nextFirstPlayer)
                state.copy(
                    phase = Phase.UPKEEP,
                    turn = nextTurn,
                    firstPlayerSeat = nextFirstPlayer,
                    activeSeat = nextFirstPlayer,
                )
            }
            in Phase.TURN_CYCLE -> {
                val next = Phase.TURN_CYCLE[Phase.TURN_CYCLE.indexOf(state.phase) + 1]
                sink += PhaseAdvanced(from = state.phase, to = next, turn = state.turn)
                state.copy(phase = next, activeSeat = state.firstPlayerSeat)
            }
            else -> error("cannot advance from ${state.phase} yet")
        }
        val fresh = if (entered.phase == Phase.UPKEEP) {
            entered.copy(investigators = entered.investigators.map { it.copy(fateThisTurn = false) })
        } else {
            entered
        }
        return fresh.withPhaseFrames()
    }

    /**
     * Runs a frame call. If the Ancient One awakens or the game ends during it,
     * the rest of the call is abandoned and the game continues from the
     * resulting state.
     */
    private inline fun untilInterrupted(call: () -> GameState): GameState =
        try {
            call()
        } catch (interruption: Interruption) {
            interruption.state
        }

    /**
     * Validates [cmd] against `state.awaiting`, hands it to the top frame of the
     * resolution stack, and [run]s to the next decision point. Returns the new
     * state with every event emitted along the way, or a failure carrying an
     * [IllegalCommandException] (state untouched) if the command doesn't fit.
     */
    fun apply(state: GameState, cmd: Command): Result<Pair<GameState, List<Event>>> {
        requireContent(state)
        val awaiting = state.awaiting
            ?: return Result.failure(
                IllegalCommandException("no input is awaited; the engine auto-advances"),
            )
        if (cmd.seat != awaiting.seat) {
            return Result.failure(
                IllegalCommandException(
                    "command from seat ${cmd.seat}, but seat ${awaiting.seat} must act",
                ),
            )
        }
        val frame = checkNotNull(state.topFrame) { "awaiting $awaiting with an empty resolution stack" }
        val sink = mutableListOf<Event>()
        val applied = try {
            untilInterrupted { frame.apply(state, cmd, RuleContext(content, sink)) }
        } catch (e: IllegalCommandException) {
            return Result.failure(e)
        }
        return Result.success(run(applied, sink) to sink.toList())
    }

    private companion object {
        /**
         * Upper bound on automatic [step]s in a single [run] before we assume a
         * non-terminating loop. Generous — a real game is well under this.
         */
        const val RUN_SAFETY_LIMIT = 10_000

        /** Phases [run] stops in. `FINAL_BATTLE` leaves this set when step 8 implements it. */
        val HALTING_PHASES = setOf(Phase.FINAL_BATTLE, Phase.GAME_OVER)
    }
}
