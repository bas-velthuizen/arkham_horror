package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseOption
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.content.Effect
import org.klavertje4.arkham.engine.content.EffectOption
import org.klavertje4.arkham.engine.event.GateBlocked
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.NoGateOpened
import org.klavertje4.arkham.engine.event.OptionChosen
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.prompt.ChooseOptionPrompt
import org.klavertje4.arkham.engine.prompt.ChooseOptionReason

/**
 * Resolves a list of [Effect]s for the investigator in [seat], in order — an
 * encounter card's entry or a location ability's option.
 *
 * A [Effect.Check] pushes a [CheckFrame] and continues with its pass or fail
 * effects; a [Effect.Choose] prompts with the options the investigator can pay
 * for (picking the only one automatically). If the investigator meets a fate
 * (0 Sanity or Stamina), the rest is abandoned: they have no more encounters
 * this turn. So it is when a gate appearing draws them through.
 *
 * @property location the location of an Arkham encounter, where
 *                    [Effect.GateAppears] and [Effect.MoveToStreet] apply;
 *                    null in an Other World
 * @property effects  what is still to resolve
 * @property check    the check whose result is awaited, while its [CheckFrame] runs
 * @property choice   the options on offer, while a [ChooseOptionPrompt] is awaited
 */
data class EffectFrame(
    val seat: Int,
    val location: AreaId?,
    val effects: List<Effect>,
    val check: Effect.Check? = null,
    val choice: List<EffectOption>? = null,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val effect = effects.firstOrNull() ?: return state.popWith(Done, ctx)
        val next = state.replaceTop(copy(effects = effects.drop(1)))
        return when (effect) {
            is Effect.Check -> state
                .replaceTop(copy(effects = effects.drop(1), check = effect))
                .push(CheckFrame(seat, effect.kind, effect.modifier, effect.difficulty))
            is Effect.Choose -> choose(next, effect.options.filter { state.investigator(seat).canPay(it) }, ctx)
            is Effect.Gain -> next.gain(seat, effect.amounts, ctx)
            is Effect.Lose -> {
                val (lost, fate) = next.lose(seat, effect.amounts, ctx)
                if (fate == null) lost else lost.popWith(Done, ctx)
            }
            is Effect.Restore -> next.restore(seat, effect.sanity, effect.stamina, ctx)
            Effect.Delayed -> next.delay(seat, ctx)
            Effect.LostInTimeAndSpace -> next.loseInTimeAndSpace(seat, ctx)
            Effect.Blessed -> next.bless(seat, Blessing.BLESSED, ctx)
            Effect.Cursed -> next.bless(seat, Blessing.CURSED, ctx)
            Effect.ReturnToArkham -> next.push(ReturnToArkhamFrame(seat))
            Effect.GateAppears -> gateAppears(next, arkhamLocation(), ctx)
            Effect.MoveToStreet -> moveToStreet(next, arkhamLocation(), ctx)
        }
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val options = checkNotNull(choice) { "no choice is on offer" }
        if (cmd !is ChooseOption) throw IllegalCommandException("an option is awaited, not ${cmd::class.simpleName}")
        val option = options.getOrNull(cmd.option) ?: throw IllegalCommandException("there is no option ${cmd.option}")
        return pick(state.copy(awaiting = null), option, ctx)
    }

    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState = when (result) {
        is CheckResult -> {
            val resolved = checkNotNull(check) { "no check was pending" }
            state.replaceTop(copy(effects = (if (result.passed) resolved.pass else resolved.fail) + effects, check = null))
        }
        else -> state
    }

    private fun choose(state: GameState, options: List<EffectOption>, ctx: RuleContext): GameState = when (options.size) {
        0 -> state
        1 -> pick(state, options.single(), ctx)
        else -> state
            .replaceTop(copy(effects = effects.drop(1), choice = options))
            .copy(awaiting = ChooseOptionPrompt(seat, ChooseOptionReason.ENCOUNTER, options.map { it.label }))
    }

    /** Pays for [option] and resolves its effects before the rest; the top frame is this one, past the choice. */
    private fun pick(state: GameState, option: EffectOption, ctx: RuleContext): GameState {
        ctx.emit(OptionChosen(seat, option.label))
        val top = state.topFrame as EffectFrame
        val paid = if (option.cost.isZero) state else state.lose(seat, option.cost, ctx).first
        return paid.replaceTop(top.copy(effects = option.effects + top.effects, choice = null))
    }

    private fun arkhamLocation(): AreaId = checkNotNull(location) { "this effect only resolves in Arkham" }

    /**
     * A gate opens at [location] (and a monster appears), drawing the
     * investigators there through and ending the encounter — unless an elder
     * sign or Kate Winthrop's Science! stops it. The location has no open gate:
     * encounters only happen where there is none.
     */
    private fun gateAppears(state: GameState, location: AreaId, ctx: RuleContext): GameState = when {
        location in state.board.elderSigns -> state.also { ctx.emit(NoGateOpened(location, GateBlocked.ELDER_SIGN)) }
        state.scienceAt(location) -> state.also { ctx.emit(NoGateOpened(location, GateBlocked.SCIENCE)) }
        else -> {
            val opened = state.openGate(location, ctx)
            if (opened.investigator(seat).position == location) opened else opened.popWith(Done, ctx)
        }
    }

    private fun moveToStreet(state: GameState, location: AreaId, ctx: RuleContext): GameState {
        val street = ctx.content.board.streetOf(location)
        ctx.emit(InvestigatorMoved(seat, state.investigator(seat).position, street))
        return state.updateInvestigator(seat) { it.copy(position = street, explored = false) }
    }
}

/** Whether the investigator has the money and clue tokens [option] costs. */
fun InvestigatorState.canPay(option: EffectOption): Boolean =
    money >= option.cost.money && clues >= option.cost.clues
