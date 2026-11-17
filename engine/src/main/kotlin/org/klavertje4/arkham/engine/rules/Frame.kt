package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState

/**
 * One entry on the **resolution stack** ([GameState.stack], top = last) — a rule
 * that is part-way through resolving: a skill check, a combat, an encounter, a
 * Mythos effect applied to each investigator in turn, …
 *
 * Nesting is the reason for the stack (`docs/02-architecture.md` §3.6): an
 * encounter can start a combat, which can start a Spell check, after which the
 * combat and then the encounter carry on. Each rule pushes a frame for the
 * sub-rule it starts and is handed that frame's [FrameResult] when it pops; no
 * frame needs to know what sits above or below it.
 *
 * While the stack is non-empty its top frame drives the engine: `Engine.step`
 * calls [step], and `Engine.apply` routes the command answering
 * [GameState.awaiting] to [apply]. Both receive the state with `this` on top and
 * must return the state with the stack updated — [replaceTop] to record the
 * frame's progress, [push] to start a child, [popWith] to finish.
 *
 * Frames are immutable values like the rest of [GameState]. The interface is
 * deliberately not sealed: frames live alongside the rules that own them, and
 * tests can define their own.
 */
interface Frame {

    /**
     * Exactly one automatic transition. Called only while this frame is on top
     * and nothing is awaited; it either makes progress, sets
     * [GameState.awaiting], or finishes with [popWith].
     */
    fun step(state: GameState, ctx: RuleContext): GameState

    /**
     * Handles [cmd], which `Engine.apply` has already checked comes from the
     * awaited seat. Must clear or replace [GameState.awaiting]. Throws
     * [IllegalCommandException] for a command this frame doesn't accept.
     */
    fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState =
        throw IllegalCommandException(
            "${this::class.simpleName} does not accept ${cmd::class.simpleName}",
        )

    /**
     * Receives the result of a child frame that has just popped; `this` is on
     * top again.
     */
    fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState =
        error("${this::class.simpleName} does not expect child results, got $result")
}

/** What a finished [Frame] hands to the frame below it. */
sealed interface FrameResult

/** A frame finished with nothing to report beyond its events. */
data object Done : FrameResult

/**
 * The outcome of a skill check.
 *
 * @property successes total successes, including those from spent clue tokens
 */
data class CheckResult(
    val seat: Int,
    val kind: CheckKind,
    val successes: Int,
    val passed: Boolean,
) : FrameResult

/**
 * An investigator dealt with every monster in an area ([MeetMonstersFrame]).
 *
 * @property evadedAll every monster was evaded: no combat happened and they
 *                     may go on moving
 */
data class MonstersMet(val evadedAll: Boolean) : FrameResult

/** The frame on top of the resolution stack, or null if it is empty. */
val GameState.topFrame: Frame? get() = stack.lastOrNull()

/** Pushes [frame]; it drives the engine until it pops. */
fun GameState.push(frame: Frame): GameState = copy(stack = stack + frame)

/** Replaces the top frame, recording its progress. */
fun GameState.replaceTop(frame: Frame): GameState {
    check(stack.isNotEmpty()) { "resolution stack is empty" }
    return copy(stack = stack.dropLast(1) + frame)
}

/**
 * Pops the top frame and hands [result] to the frame below it, if any. With no
 * parent the result is dropped — the events already record it — and the turn
 * structure resumes.
 */
fun GameState.popWith(result: FrameResult, ctx: RuleContext): GameState {
    check(stack.isNotEmpty()) { "resolution stack is empty" }
    val popped = copy(stack = stack.dropLast(1))
    return popped.topFrame?.onChildResult(popped, result, ctx) ?: popped
}
