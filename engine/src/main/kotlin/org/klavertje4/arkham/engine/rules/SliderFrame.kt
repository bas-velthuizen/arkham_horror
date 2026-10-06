package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.command.SetSliders
import org.klavertje4.arkham.engine.event.SlidersSet
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.SliderPrompt

/**
 * One investigator places their skill sliders: freely during setup ([free]),
 * otherwise moving them a total of at most Focus stops (Upkeep step 3).
 */
data class SliderFrame(
    val seat: Int,
    val free: Boolean,
) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val investigator = state.investigator(seat)
        val maxStops = if (free) null else investigator.focus
        return state.copy(awaiting = SliderPrompt(seat, investigator.sliders, maxStops))
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        if (cmd !is SetSliders) {
            throw IllegalCommandException("sliders are awaited, not ${cmd::class.simpleName}")
        }
        val investigator = state.investigator(seat)
        val stops = investigator.sliders.stopsTo(cmd.sliders)
        if (!free && stops > investigator.focus) {
            throw IllegalCommandException("moving the sliders $stops stops exceeds Focus ${investigator.focus}")
        }
        ctx.emit(SlidersSet(seat, cmd.sliders))
        return state
            .copy(awaiting = null)
            .updateInvestigator(seat) { it.copy(sliders = cmd.sliders) }
            .popWith(Done, ctx)
    }
}
