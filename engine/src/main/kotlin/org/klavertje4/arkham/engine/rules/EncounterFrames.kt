package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseOption
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.content.AreaKind
import org.klavertje4.arkham.engine.content.EffectOption
import org.klavertje4.arkham.engine.event.DrawnThroughGate
import org.klavertje4.arkham.engine.event.GateCardDrawn
import org.klavertje4.arkham.engine.event.LocationAbilityUsed
import org.klavertje4.arkham.engine.event.LocationEncounterDrawn
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.GateMarkerId
import org.klavertje4.arkham.engine.model.choice
import org.klavertje4.arkham.engine.prompt.ChooseOptionPrompt
import org.klavertje4.arkham.engine.prompt.ChooseOptionReason

/**
 * One investigator's Arkham Encounter (`docs/01-rules-and-entities.md` §3,
 * Phase III). Only an investigator on a location has one, and not after
 * meeting a fate this turn:
 *
 * - **open gate, no explored marker**: drawn through to the Other World's first
 *   area (not delayed);
 * - **open gate, explored marker**: may close or seal the gate (step 7; for now
 *   nothing happens);
 * - **no gate**: shuffles the neighborhood's location deck and resolves the
 *   drawn card's entry for this location ([EffectFrame]). At a location with a
 *   special ability ([org.klavertje4.arkham.engine.content.LocationAbility]),
 *   they may use it instead: the first option is the encounter, the others
 *   are the ability's options they can pay for.
 */
data class ArkhamEncounterFrame(val seat: Int) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val location = state.investigator(seat).position
        if (state.investigator(seat).fateThisTurn || ctx.content.board.area(location).kind != AreaKind.LOCATION) {
            return state.popWith(Done, ctx)
        }
        val gate = state.board.gates[location]
        if (gate != null) {
            return if (state.investigator(seat).explored) state.popWith(Done, ctx) else drawThrough(state, location, gate, ctx)
        }
        val ability = ctx.content.locationAbilities[location]
        val options = abilityOptions(state, location, ctx)
        if (ability == null || options.isEmpty()) return encounter(state, location, ctx)
        return state.copy(
            awaiting = ChooseOptionPrompt(
                seat,
                ChooseOptionReason.ENCOUNTER_OR_LOCATION_ABILITY,
                listOf(HAVE_AN_ENCOUNTER) + options.map { "${ability.name}: ${it.label}" },
            ),
        )
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        if (cmd !is ChooseOption) throw IllegalCommandException("an option is awaited, not ${cmd::class.simpleName}")
        val location = state.investigator(seat).position
        val options = abilityOptions(state, location, ctx)
        val chosen = state.copy(awaiting = null)
        if (cmd.option == 0) return encounter(chosen, location, ctx)
        val option = options.getOrNull(cmd.option - 1) ?: throw IllegalCommandException("there is no option ${cmd.option}")
        ctx.emit(LocationAbilityUsed(seat, location, option.label))
        val paid = if (option.cost.isZero) chosen else chosen.lose(seat, option.cost, ctx).first
        return paid.replaceTop(EffectFrame(seat, location, option.effects))
    }

    private fun abilityOptions(state: GameState, location: AreaId, ctx: RuleContext): List<EffectOption> =
        ctx.content.locationAbilities[location]?.options.orEmpty().filter { state.investigator(seat).canPay(it) }

    private fun drawThrough(state: GameState, location: AreaId, gate: GateMarkerId, ctx: RuleContext): GameState {
        val to = ctx.content.board.otherWorld(ctx.content.gateMarker(gate).otherWorld).area1
        ctx.emit(DrawnThroughGate(seat, location, to, delayed = false))
        return state.updateInvestigator(seat) { it.copy(position = to) }.popWith(Done, ctx)
    }

    private fun encounter(state: GameState, location: AreaId, ctx: RuleContext): GameState {
        val neighborhood = checkNotNull(ctx.content.board.area(location).neighborhood)
        val (card, rng) = state.rng.choice(ctx.content.locationDeck(neighborhood))
        ctx.emit(LocationEncounterDrawn(seat, location, card.id))
        return state
            .copy(rng = rng)
            .replaceTop(EffectFrame(seat, location, card.encounters.getValue(location).effects))
    }

    companion object {
        /** The first option at a location with a special ability. */
        const val HAVE_AN_ENCOUNTER = "Have an encounter"
    }
}

/**
 * One investigator's Other World Encounter (`docs/01-rules-and-entities.md`
 * §3, Phase IV). An investigator in an Other World area draws gate cards until
 * one's colour matches an encounter symbol of that world, putting the others on
 * the bottom; resolves its entry for the world (or its "Other" entry) with an
 * [EffectFrame]; and puts it on the bottom too.
 *
 * An empty gate deck — only possible in test fixtures — means no encounter.
 */
data class OtherWorldEncounterFrame(val seat: Int) : Frame {

    override fun step(state: GameState, ctx: RuleContext): GameState {
        val area = ctx.content.board.area(state.investigator(seat).position)
        val world = area.otherWorld?.let(ctx.content.board::otherWorld) ?: return state.popWith(Done, ctx)
        var deck = state.gateDeck
        repeat(deck.size) {
            val id = deck.first()
            val card = ctx.content.gateCard(id)
            val match = card.color in world.encounterSymbols
            ctx.emit(GateCardDrawn(seat, id, match))
            deck = deck.drop(1) + id
            if (match) {
                return state
                    .copy(gateDeck = deck)
                    .replaceTop(EffectFrame(seat, location = null, effects = card.encounterIn(world.id).effects))
            }
        }
        return state.copy(gateDeck = deck).popWith(Done, ctx)
    }
}
