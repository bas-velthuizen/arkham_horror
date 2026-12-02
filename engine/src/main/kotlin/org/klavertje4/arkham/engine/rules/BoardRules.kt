package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.event.AncientOneAwakened
import org.klavertje4.arkham.engine.event.CluesDiscarded
import org.klavertje4.arkham.engine.event.CluesPickedUp
import org.klavertje4.arkham.engine.event.DoomAdvanced
import org.klavertje4.arkham.engine.event.DrawnThroughGate
import org.klavertje4.arkham.engine.event.GameEnded
import org.klavertje4.arkham.engine.event.GateClosed
import org.klavertje4.arkham.engine.event.GateOpened
import org.klavertje4.arkham.engine.event.GateSealed
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.LocationClosed
import org.klavertje4.arkham.engine.event.MonsterAppeared
import org.klavertje4.arkham.engine.event.MonstersReturnedToCup
import org.klavertje4.arkham.engine.event.OutskirtsCleared
import org.klavertje4.arkham.engine.event.PhaseAdvanced
import org.klavertje4.arkham.engine.event.TerrorRose
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.AwakenReason
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.Outcome
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.VictoryKind
import org.klavertje4.arkham.engine.model.choice

/*
 * Rules that change the board, shared by the frames that trigger them: gates
 * opening, monsters appearing and leaving, the doom and terror tracks, and the
 * Ancient One awakening (`docs/01-rules-and-entities.md` §2–3).
 *
 * Any of these can awaken the Ancient One, which ends the current phase on the
 * spot: [awaken] throws [AncientOneAwoke], which `Engine` catches, so no rule
 * carries on after it.
 */

/**
 * Thrown to abandon whatever was resolving: the Ancient One awoke
 * ([AncientOneAwoke]) or the game is over ([endInVictory], [endInDefeat]). `Engine` catches it
 * around every frame call and continues from [state].
 */
open class Interruption(val state: GameState) : RuntimeException(null, null, false, false)

/** Thrown by [awaken]; see [Interruption]. */
class AncientOneAwoke(state: GameState) : Interruption(state)

/** The investigators lose: the game ends on the spot. Never returns; see [Interruption]. */
fun GameState.endInDefeat(reason: String, ctx: RuleContext): Nothing {
    val outcome = Outcome.Defeat(reason)
    ctx.emit(GameEnded(outcome))
    throw Interruption(copy(phase = Phase.GAME_OVER, outcome = outcome, stack = emptyList(), awaiting = null))
}

/** The investigators win: the game ends on the spot. Never returns; see [Interruption]. */
fun GameState.endInVictory(kind: VictoryKind, ctx: RuleContext): Nothing {
    val outcome = Outcome.Victory(kind)
    ctx.emit(GameEnded(outcome))
    throw Interruption(copy(phase = Phase.GAME_OVER, outcome = outcome, stack = emptyList(), awaiting = null))
}

/**
 * The investigator in [seat] closes the gate on [location] and takes its marker
 * as a gate trophy. Monsters with its dimension symbol return to the cup
 * (trophies are unaffected), and explored markers there are discarded.
 */
fun GameState.closeGate(seat: Int, location: AreaId, ctx: RuleContext): GameState {
    val marker = board.gates.getValue(location)
    val dimension = ctx.content.gateMarker(marker).dimension
    ctx.emit(GateClosed(seat, location, marker))
    var s = copy(board = board.copy(gates = board.gates - location))
        .updateInvestigator(seat) { it.copy(gateTrophies = it.gateTrophies + marker) }
    for (other in s.seatsAt(location)) s = s.updateInvestigator(other) { it.copy(explored = false) }
    val monsters = s.board.monsters.keys.filter { ctx.content.monster(it).dimension == dimension }
    return s.returnToCup(monsters.sortedBy { it.value }, ctx)
}

/** The investigator in [seat] spends clue tokens to put an elder sign on [location], whose gate they just closed. */
fun GameState.sealGate(seat: Int, location: AreaId, ctx: RuleContext): GameState {
    val spent = lose(seat, Amounts(clues = CLUES_TO_SEAL), ctx).first
    ctx.emit(GateSealed(seat, location))
    return spent.copy(board = spent.board.copy(elderSigns = spent.board.elderSigns + location))
}

/**
 * Ends the game if closing (and perhaps sealing) a gate has won it
 * (`docs/01-rules-and-entities.md` §2): no open gates and at least as many gate
 * trophies as seats, or six elder signs on the board.
 */
fun GameState.checkVictoryAfterClosing(ctx: RuleContext): GameState {
    // Devoured seats' trophies count: revisit after step 13 (docs/02-architecture.md, step 7).
    val trophies = investigators.sumOf { it.gateTrophies.size }
    if (board.gates.isEmpty() && trophies >= seatCount) endInVictory(VictoryKind.CLOSE_GATES, ctx)
    if (board.elderSigns.size >= ELDER_SIGNS_TO_WIN) endInVictory(VictoryKind.SEAL_GATES, ctx)
    return this
}

/**
 * The Ancient One awakens: the doom track fills, everything on the resolution
 * stack is abandoned, and the final battle begins ([FinalBattleFrame]). Never
 * returns; see [AncientOneAwoke].
 */
fun GameState.awaken(reason: AwakenReason, ctx: RuleContext): Nothing {
    val track = ctx.content.ancientOne(ancientOne).doomTrack
    ctx.emit(AncientOneAwakened(ancientOne, reason, track))
    ctx.emit(PhaseAdvanced(from = phase, to = Phase.FINAL_BATTLE, turn = turn))
    throw AncientOneAwoke(copy(phase = Phase.FINAL_BATTLE, doom = track, stack = listOf(FinalBattleFrame()), awaiting = null))
}

/** Adds a doom token; a full doom track awakens the Ancient One. */
fun GameState.addDoom(ctx: RuleContext): GameState {
    val track = ctx.content.ancientOne(ancientOne).doomTrack
    val next = copy(doom = doom + 1)
    ctx.emit(DoomAdvanced(next.doom, track))
    return if (next.doom >= track) next.awaken(AwakenReason.DOOM_TRACK_FULL, ctx) else next
}

/**
 * Raises the terror level by one, closing the shop that closes at the new
 * level. At terror 10 the level can't rise further and a doom token is added
 * instead. (Returning a random Ally to the box arrives with the Ally deck.)
 */
fun GameState.raiseTerror(ctx: RuleContext): GameState {
    if (terror >= GameState.MAX_TERROR) return addDoom(ctx)
    val level = terror + 1
    ctx.emit(TerrorRose(level))
    return ctx.content.board.closingAtTerror(level).fold(copy(terror = level)) { s, area -> s.closeLocation(area, ctx) }
}

/** Closes [location], moving the investigators and monsters in it to its street. */
fun GameState.closeLocation(location: AreaId, ctx: RuleContext): GameState {
    if (location in board.closed) return this
    ctx.emit(LocationClosed(location))
    val street = ctx.content.board.streetOf(location)
    var s = copy(board = board.copy(closed = board.closed + location))
    for (seat in s.seatsAt(location)) {
        ctx.emit(InvestigatorMoved(seat, location, street))
        s = s.updateInvestigator(seat) { it.copy(position = street, explored = false) }
    }
    for (marker in s.board.monstersIn(location)) s = s.moveMonsterTo(marker, street, ctx)
    return s
}

/** Whether Kate Winthrop's Science! keeps gates and monsters from appearing in [area]. */
fun GameState.scienceAt(area: AreaId): Boolean =
    seatsAt(area).any { investigator(it).ability == AbilityId.SCIENCE }

/** The investigator in [seat] takes every clue token in [area]. */
fun GameState.pickUpClues(seat: Int, area: AreaId, ctx: RuleContext): GameState {
    val clues = board.cluesAt(area)
    if (clues == 0) return this
    ctx.emit(CluesPickedUp(seat, area, clues))
    return copy(board = board.withClues(area, 0))
        .updateInvestigator(seat) { it.copy(clues = it.clues + clues) }
}

/**
 * A gate opens on [location], which has neither a gate nor an elder sign
 * (`docs/01-rules-and-entities.md` §3, Phase V step 1): add a doom token, then
 * draw a gate marker (none left awakens the Ancient One), discard the clue
 * tokens there, and draw the investigators there through to the Other World's
 * first area, delayed. Too many open gates awaken the Ancient One; otherwise a
 * monster appears (two with five or more players).
 */
fun GameState.openGate(location: AreaId, ctx: RuleContext): GameState {
    var s = addDoom(ctx)
    val marker = s.gateStack.firstOrNull() ?: s.awaken(AwakenReason.NO_GATE_MARKERS, ctx)
    val gate = ctx.content.gateMarker(marker)
    val world = ctx.content.board.otherWorld(gate.otherWorld)
    ctx.emit(GateOpened(location, marker, gate.otherWorld))
    s = s.copy(gateStack = s.gateStack.drop(1), board = s.board.copy(gates = s.board.gates + (location to marker)))

    val clues = s.board.cluesAt(location)
    if (clues > 0) {
        ctx.emit(CluesDiscarded(location, clues))
        s = s.copy(board = s.board.withClues(location, 0))
    }
    for (seat in s.seatsAt(location)) {
        ctx.emit(DrawnThroughGate(seat, location, world.area1))
        s = s.updateInvestigator(seat) { it.copy(position = world.area1, delayed = true, explored = false) }
    }

    if (s.board.gates.size >= s.gatesToAwaken) return s.awaken(AwakenReason.TOO_MANY_GATES, ctx)
    repeat(if (seatCount >= MANY_PLAYERS) 2 else 1) { s = s.spawnMonster(location, ctx) }
    return s
}

/** Open gates that awaken the Ancient One: 8 for 1–2 players, 7 for 3–4, 6 for 5–6, 5 for 7–8. */
val GameState.gatesToAwaken: Int get() = 8 - (seatCount - 1) / 2

/**
 * Draws a monster from the cup and places it in [area], or in the Outskirts if
 * Arkham is at the monster limit. An overfull Outskirts returns to the cup and
 * raises the terror level. An empty cup awakens the Ancient One, and so does
 * twice the normal monster limit in Arkham at terror 10.
 */
fun GameState.spawnMonster(area: AreaId, ctx: RuleContext): GameState {
    if (monsterCup.isEmpty()) return awaken(AwakenReason.MONSTER_CUP_EMPTY, ctx)
    val (marker, rng) = rng.choice(monsterCup)
    val limit = monsterLimit
    val toOutskirts = limit != null && arkhamMonsterCount(ctx) >= limit
    val placed = if (toOutskirts) ctx.content.board.outskirts else area
    ctx.emit(MonsterAppeared(marker, ctx.content.monster(marker).id, placed))
    var s = copy(rng = rng, monsterCup = monsterCup - marker).moveMonster(marker, placed)

    if (toOutskirts) s = s.clearOverfullOutskirts(ctx)
    if (s.terror >= GameState.MAX_TERROR && s.arkhamMonsterCount(ctx) >= 2 * s.normalMonsterLimit) {
        return s.awaken(AwakenReason.TOO_MANY_MONSTERS, ctx)
    }
    return s
}

private fun GameState.clearOverfullOutskirts(ctx: RuleContext): GameState {
    val outskirts = board.monstersIn(ctx.content.board.outskirts)
    if (outskirts.size <= outskirtsLimit) return this
    ctx.emit(OutskirtsCleared(outskirts))
    return inCup(outskirts).raiseTerror(ctx)
}

/** Monsters in Arkham's streets and locations and in the Sky — what the monster limit counts. */
fun GameState.arkhamMonsterCount(ctx: RuleContext): Int =
    board.monsters.values.count { it != ctx.content.board.outskirts }

/** Puts [marker] in [area] (from wherever it was). */
fun GameState.moveMonster(marker: MonsterMarkerId, area: AreaId): GameState =
    copy(board = board.copy(monsters = board.monsters + (marker to area)))

/** Returns [markers] from the board to the monster cup. */
fun GameState.returnToCup(markers: List<MonsterMarkerId>, ctx: RuleContext): GameState {
    if (markers.isEmpty()) return this
    ctx.emit(MonstersReturnedToCup(markers))
    return inCup(markers)
}

private fun GameState.inCup(markers: List<MonsterMarkerId>): GameState =
    copy(monsterCup = monsterCup + markers, board = board.copy(monsters = board.monsters - markers.toSet()))

/** From this many players on, two monsters appear at each opening gate. */
private const val MANY_PLAYERS = 5

/** Clue tokens spent to seal a gate just closed. */
const val CLUES_TO_SEAL = 5

private const val ELDER_SIGNS_TO_WIN = 6
