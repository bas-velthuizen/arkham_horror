package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.command.Evade
import org.klavertje4.arkham.engine.command.Fight
import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.content.MonsterAbility
import org.klavertje4.arkham.engine.event.CombatStarted
import org.klavertje4.arkham.engine.event.MonsterDefeated
import org.klavertje4.arkham.engine.event.MonsterEvaded
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.prompt.FightOrEvadePrompt

/*
 * Combat and evading (`docs/01-rules-and-entities.md` §4, combat).
 * Weapons, spells and the abilities that only matter with them (Physical /
 * Magical Resistance and Immunity, Undead) arrive with possessions in step 12;
 * monsters' own rules text is not implemented.
 */

/**
 * The investigator in [seat] deals with each monster in [area], one at a time:
 * evade it (an Evade check against its awareness) or fight it ([CombatFrame]).
 * A failed evade costs the monster's combat damage and starts combat. A monster
 * evaded or fled from stays in the area but is not met again here.
 *
 * Stops early if the investigator meets a fate. Pops with [MonstersMet].
 *
 * shortcut: monsters are met in marker order; the rules let the player pick the
 * order, which matters only when a failed evade ends movement — build-order
 * step 11 adds a choose-monster prompt.
 *
 * @property met      monsters already dealt with (or being dealt with)
 * @property evading  the monster whose Evade check is running
 * @property evadedAll no combat has happened
 */
data class MeetMonstersFrame(
    val seat: Int,
    val area: AreaId,
    val met: Set<MonsterMarkerId> = emptySet(),
    val evading: MonsterMarkerId? = null,
    val evadedAll: Boolean = true,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        if (investigator.devoured || investigator.position != area) return state.popWith(MonstersMet(evadedAll = false), ctx)
        val marker = state.board.monstersIn(area).firstOrNull { it !in met } ?: return state.popWith(MonstersMet(evadedAll), ctx)
        return state.copy(awaiting = FightOrEvadePrompt(seat, marker, inCombat = false, canFlee = true))
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val marker = (state.awaiting as FightOrEvadePrompt).monster
        val answered = state.copy(awaiting = null)
        return when (cmd) {
            is Fight -> answered.replaceTop(copy(met = met + marker, evadedAll = false)).push(CombatFrame(seat, marker))
            is Evade -> answered
                .replaceTop(copy(met = met + marker, evading = marker))
                .push(CheckFrame(seat, CheckKind.EVADE, ctx.content.monster(marker).awareness))
            else -> throw IllegalCommandException("Fight or Evade is awaited, not ${cmd::class.simpleName}")
        }
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState {
        val marker = evading ?: return state // a combat is over: on to the next monster
        if ((result as CheckResult).passed) {
            ctx.emit(MonsterEvaded(seat, marker))
            return state.replaceTop(copy(evading = null))
        }
        val (hurt, fate) = state
            .replaceTop(copy(evading = null, evadedAll = false))
            .lose(seat, Amounts(stamina = state.monster(marker, ctx).combat.damage), ctx)
        return if (fate != null) hurt else hurt.push(CombatFrame(seat, marker))
    }
}

/**
 * The investigator in [seat] is in combat with [marker]:
 *
 * 1. a **Horror check** (Will + horror rating), unless the monster has none;
 *    failing loses its horror damage in Sanity, passing still loses its
 *    Nightmarish rating;
 * 2. then, until combat ends, **fight** (a Combat check: Fight + combat rating,
 *    difficulty = toughness) or **flee** (an Evade check against awareness, not
 *    against an Ambush monster). Failing either loses its combat damage in
 *    Stamina. A passed Combat check defeats the monster: Overwhelming still
 *    costs Stamina, and it becomes a trophy
 *    (or goes back to the cup if Endless).
 *
 * Combat ends when the monster is defeated or fled from, or the investigator
 * meets a fate (the monster stays). Pops with [Done].
 */
data class CombatFrame(
    val seat: Int,
    val marker: MonsterMarkerId,
    val started: Boolean = false,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val monster = state.monster(marker, ctx)
        if (!started) {
            ctx.emit(CombatStarted(seat, marker))
            val next = state.replaceTop(copy(started = true))
            val horror = monster.horror ?: return next
            return next.push(CheckFrame(seat, CheckKind.HORROR, horror.modifier))
        }
        val canFlee = MonsterAbility.AMBUSH !in monster.abilities
        return state.copy(awaiting = FightOrEvadePrompt(seat, marker, inCombat = true, canFlee = canFlee))
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val prompt = state.awaiting as FightOrEvadePrompt
        val monster = state.monster(marker, ctx)
        val answered = state.copy(awaiting = null)
        return when (cmd) {
            is Fight -> answered.push(CheckFrame(seat, CheckKind.COMBAT, monster.combat.modifier, monster.toughness))
            is Evade -> {
                if (!prompt.canFlee) throw IllegalCommandException("an Ambush monster cannot be fled from")
                answered.push(CheckFrame(seat, CheckKind.EVADE, monster.awareness))
            }
            else -> throw IllegalCommandException("Fight or Evade is awaited, not ${cmd::class.simpleName}")
        }
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState {
        val check = result as CheckResult
        val monster = state.monster(marker, ctx)
        return when {
            check.kind == CheckKind.HORROR && check.passed ->
                if (monster.nightmarish == 0) state else endOnFate(state.lose(seat, Amounts(sanity = monster.nightmarish), ctx), ctx)
            check.kind == CheckKind.HORROR -> endOnFate(state.lose(seat, Amounts(sanity = checkNotNull(monster.horror).damage), ctx), ctx)
            !check.passed -> endOnFate(state.lose(seat, Amounts(stamina = monster.combat.damage), ctx), ctx)
            check.kind == CheckKind.EVADE -> state.also { ctx.emit(MonsterEvaded(seat, marker)) }.popWith(Done, ctx)
            else -> defeat(state, ctx)
        }
    }

    private fun endOnFate(lost: Pair<GameState, *>, ctx: RuleContext): GameState =
        if (lost.second == null) lost.first else lost.first.popWith(Done, ctx)

    private fun defeat(state: GameState, ctx: RuleContext): GameState {
        val monster = state.monster(marker, ctx)
        val endless = MonsterAbility.ENDLESS in monster.abilities
        ctx.emit(MonsterDefeated(seat, marker, trophy = !endless))
        val removed = state.copy(board = state.board.copy(monsters = state.board.monsters - marker))
        val placed = if (endless) {
            removed.copy(monsterCup = removed.monsterCup + marker)
        } else {
            removed.updateInvestigator(seat) { it.copy(monsterTrophies = it.monsterTrophies + marker) }
        }
        val after = if (monster.overwhelming == 0) {
            placed
        } else {
            placed.lose(seat, Amounts(stamina = monster.overwhelming), ctx).first
        }
        return after.yigAngeredByDefeat(monster, ctx).popWith(Done, ctx)
    }
}
