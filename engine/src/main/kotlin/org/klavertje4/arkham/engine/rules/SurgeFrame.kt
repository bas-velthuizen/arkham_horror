package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseArea
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason

/**
 * Places a monster surge's monsters (`docs/01-rules-and-entities.md` §3,
 * Phase V). Each gate gets [perGate] monsters; when the total doesn't divide
 * evenly, the first player picks which gates get the [extra] ones, one at a
 * time. Then the monsters appear, gate by gate ([spawnMonster]: the monster
 * limit, the Outskirts and an empty cup all apply).
 *
 * @property perGate monsters to place at each gate so far
 * @property extra   extra monsters still to assign, one per gate at most
 */
data class SurgeFrame(
    val perGate: Map<AreaId, Int>,
    val extra: Int,
) : Frame {
    init {
        require(extra in 0 until perGate.size) { "$extra extra monsters for ${perGate.size} gates" }
    }

    /** Gates that haven't been given an extra monster yet. */
    private val withoutExtra: Set<AreaId> get() {
        val base = perGate.values.min()
        return perGate.filterValues { it == base }.keys
    }

    override fun step(state: GameState, ctx: RuleContext): GameState {
        if (extra > 0) {
            val choices = withoutExtra
            if (choices.size == extra) return state.replaceTop(assign(choices))
            return state.copy(awaiting = ChooseAreaPrompt(state.firstPlayerSeat, ChooseAreaReason.SURGE_EXTRA_MONSTER, choices))
        }
        var s = state
        for ((gate, count) in perGate.entries.sortedBy { it.key.value }) {
            repeat(count) {
                s = s.spawnMonster(gate, ctx)
                if (s.awake) return s
            }
        }
        return s.popWith(Done, ctx)
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val prompt = state.awaiting
        if (cmd !is ChooseArea || prompt !is ChooseAreaPrompt) {
            throw IllegalCommandException("${cmd::class.simpleName} does not answer $prompt")
        }
        if (cmd.area !in prompt.choices) throw IllegalCommandException("'${cmd.area.value}' can't take an extra monster")
        return state.copy(awaiting = null).replaceTop(assign(setOf(cmd.area)))
    }

    private fun assign(gates: Set<AreaId>) = SurgeFrame(
        perGate = perGate.mapValues { (gate, count) -> if (gate in gates) count + 1 else count },
        extra = extra - gates.size,
    )
}
