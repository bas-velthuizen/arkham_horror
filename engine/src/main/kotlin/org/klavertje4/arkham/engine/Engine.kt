package org.klavertje4.arkham.engine

import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.event.FirstPlayerPassed
import org.klavertje4.arkham.engine.event.GameStarted
import org.klavertje4.arkham.engine.event.PhaseAdvanced
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.RngState
import org.klavertje4.arkham.engine.rules.topFrame

/** A [Command] that does not match what the engine is currently awaiting. */
class IllegalCommandException(message: String) : RuntimeException(message)

/**
 * The rules engine: a pure function `(GameState, Command) → (Events, GameState)`.
 * No Spring, no I/O, no wall-clock, no unseeded randomness.
 *
 * ### Loop (see `docs/02-architecture.md` §3.3)
 * - [run] auto-advances via [step] until a [org.klavertje4.arkham.engine.prompt.PendingPrompt]
 *   is required (`state.awaiting != null`) or the game ends ([Phase.GAME_OVER]).
 * - [step] performs exactly one automatic transition.
 * - [apply] validates a player [Command] against `state.awaiting`, emits events,
 *   then [run]s to the next decision point.
 *
 * While the resolution stack (`state.stack`) is non-empty, its top
 * [org.klavertje4.arkham.engine.rules.Frame] drives both [step] and [apply];
 * otherwise [step] advances the turn structure (§3.6).
 *
 * ### Through milestone-1 step 2 — no phase rules yet
 * With an empty stack, [step] does **turn-structure plumbing only**: it cycles
 * the five phases and passes the First Player marker at end of turn. No phase
 * pushes frames yet and no victory/defeat rule exists — so on a fresh game [run]
 * would never terminate. Until build-order steps 7–8 land, drive [step]
 * directly for a bounded number of iterations, or give the stack a frame that
 * ends the game; [run] keeps a safety valve so an accidental call fails loudly
 * instead of hanging.
 */
object Engine {

    /**
     * Upper bound on automatic [step]s in a single [run] before we assume a
     * non-terminating loop. Generous — a real game is well under this. Remove
     * once genuine end-of-game rules exist.
     */
    private const val RUN_SAFETY_LIMIT = 10_000

    /**
     * Creates a fresh game in [Phase.UPKEEP] of turn 1, seat 0 holding the First
     * Player marker, one seat per entry in [investigators]. Emits a single
     * [GameStarted].
     */
    fun newGame(
        id: GameId,
        seed: Long,
        investigators: List<InvestigatorState>,
        content: ContentVersion,
    ): Pair<GameState, List<Event>> {
        val state = GameState(
            id = id,
            seed = seed,
            rng = RngState.seeded(seed),
            content = content,
            phase = Phase.UPKEEP,
            turn = 1,
            firstPlayerSeat = 0,
            activeSeat = 0,
            investigators = investigators,
            stack = emptyList(),
            awaiting = null,
            outcome = null,
        )
        return state to listOf(GameStarted(seed, state.seatCount))
    }

    /** Advances automatically until input is required or the game ends. */
    fun run(state: GameState, sink: MutableList<Event>): GameState {
        var current = state
        var steps = 0
        while (current.awaiting == null && current.phase != Phase.GAME_OVER) {
            check(steps++ < RUN_SAFETY_LIMIT) {
                "Engine.run exceeded $RUN_SAFETY_LIMIT steps without blocking or ending. " +
                    "No victory/defeat rules exist yet (build-order steps 7–8); " +
                    "drive Engine.step directly until they land."
            }
            current = step(current, sink)
        }
        return current
    }

    /**
     * Exactly one automatic transition: the top frame's, if the resolution stack
     * is non-empty. Otherwise advance to the next turn phase, wrapping
     * `MYTHOS → UPKEEP` with `turn++` and the First Player marker passing one
     * seat to the left.
     */
    fun step(state: GameState, sink: MutableList<Event>): GameState {
        require(state.awaiting == null) { "cannot step while awaiting ${state.awaiting}" }
        state.topFrame?.let { return it.step(state, sink) }
        require(state.phase in Phase.TURN_CYCLE) {
            "step() cannot advance from ${state.phase} yet"
        }

        val idx = Phase.TURN_CYCLE.indexOf(state.phase)
        val isEndOfTurn = idx == Phase.TURN_CYCLE.lastIndex

        return if (isEndOfTurn) {
            val nextFirstPlayer = (state.firstPlayerSeat + 1) % state.seatCount
            val nextTurn = state.turn + 1
            sink += PhaseAdvanced(from = state.phase, to = Phase.UPKEEP, turn = nextTurn)
            sink += FirstPlayerPassed(nextFirstPlayer)
            state.copy(
                phase = Phase.UPKEEP,
                turn = nextTurn,
                firstPlayerSeat = nextFirstPlayer,
                activeSeat = nextFirstPlayer,
            )
        } else {
            val nextPhase = Phase.TURN_CYCLE[idx + 1]
            sink += PhaseAdvanced(from = state.phase, to = nextPhase, turn = state.turn)
            state.copy(phase = nextPhase, activeSeat = state.firstPlayerSeat)
        }
    }

    /**
     * Validates [cmd] against `state.awaiting`, hands it to the top frame of the
     * resolution stack, and [run]s to the next decision point. Returns the new
     * state with every event emitted along the way, or a failure carrying an
     * [IllegalCommandException] (state untouched) if the command doesn't fit.
     */
    fun apply(state: GameState, cmd: Command): Result<Pair<GameState, List<Event>>> {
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
            frame.apply(state, cmd, sink)
        } catch (e: IllegalCommandException) {
            return Result.failure(e)
        }
        return Result.success(run(applied, sink) to sink.toList())
    }
}
