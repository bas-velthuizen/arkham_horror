package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.command.ChooseInvestigator
import org.klavertje4.arkham.engine.command.ChooseNoInvestigator
import org.klavertje4.arkham.engine.command.Command
import org.klavertje4.arkham.engine.content.MythosCard
import org.klavertje4.arkham.engine.content.MythosType
import org.klavertje4.arkham.engine.event.ClueTokenPlaced
import org.klavertje4.arkham.engine.event.EnvironmentEnteredPlay
import org.klavertje4.arkham.engine.event.GateBlocked
import org.klavertje4.arkham.engine.event.HeadlineResolved
import org.klavertje4.arkham.engine.event.MonsterSurge
import org.klavertje4.arkham.engine.event.MythosCardDiscarded
import org.klavertje4.arkham.engine.event.MythosCardDrawn
import org.klavertje4.arkham.engine.event.MythosDeckReshuffled
import org.klavertje4.arkham.engine.event.NoGateOpened
import org.klavertje4.arkham.engine.event.RumorEnteredPlay
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MythosCardId
import org.klavertje4.arkham.engine.model.shuffled
import org.klavertje4.arkham.engine.prompt.ChooseInvestigatorPrompt
import org.klavertje4.arkham.engine.prompt.ChooseInvestigatorReason
import kotlin.math.max

/**
 * The Mythos phase (`docs/01-rules-and-entities.md` §3, Phase V): the first
 * player draws one Mythos card and resolves it in order.
 *
 * 1. **Gate** at the card's gate location: an elder sign (or Kate Winthrop's
 *    Science!) stops it; an open gate there causes a **monster surge**
 *    ([SurgeFrame]); otherwise a gate opens ([openGate]).
 * 2. **Clue** token on the card's clue location, unless a gate is open there.
 *    An investigator there may take it at once: a lone investigator decides
 *    for themselves; if several are there, the first player picks who, or
 *    leaves it.
 * 3. **Move monsters** listed in the card's movement boxes ([MonsterMovementFrame]).
 * 4. **Ability**: a Headline resolves ([MythosAbilities]) and is discarded; an
 *    Environment replaces the one in play; a Rumor comes into play unless one
 *    already is, in which case the new one is discarded.
 *
 * During setup ([setup]) the first Mythos card is resolved the same way, except
 * that Rumors are discarded and replaced until another card comes up. Setup
 * doesn't reshuffle those discards, so a draw pile that runs out of other cards
 * resolves no card at all.
 *
 * An empty Mythos deck *and* discard pile — only possible in test fixtures —
 * makes the phase pass without a card.
 */
data class MythosFrame(
    val setup: Boolean = false,
    val stage: Stage = Stage.DRAW,
    val card: MythosCardId? = null,
) : Frame {

    enum class Stage { DRAW, GATE, CLUE, MOVE, ABILITY }

    override fun step(state: GameState, ctx: RuleContext): GameState = when (stage) {
        Stage.DRAW -> draw(state, ctx)
        Stage.GATE -> gate(state, ctx)
        Stage.CLUE -> clue(state, ctx)
        Stage.MOVE -> state
            .replaceTop(copy(stage = Stage.ABILITY))
            .push(MonsterMovementFrame(card(ctx).blackMoves, card(ctx).whiteMoves))
        Stage.ABILITY -> ability(state, ctx)
    }

    override fun apply(state: GameState, cmd: Command, ctx: RuleContext): GameState {
        val prompt = state.awaiting
        if (prompt !is ChooseInvestigatorPrompt) throw IllegalCommandException("${cmd::class.simpleName} does not answer $prompt")
        return when (cmd) {
            is ChooseInvestigator -> {
                if (cmd.target !in prompt.choices) {
                    throw IllegalCommandException("seat ${cmd.target} cannot take the clue token")
                }
                state.copy(awaiting = null).pickUpClues(cmd.target, checkNotNull(card(ctx).clueLocation), ctx)
            }
            is ChooseNoInvestigator -> {
                if (!prompt.mayDecline) throw IllegalCommandException("someone must take the clue token")
                state.copy(awaiting = null)
            }
            else -> throw IllegalCommandException("${cmd::class.simpleName} does not answer $prompt")
        }
    }

    /** Children ([SurgeFrame], [MonsterMovementFrame]) report [Done]; the stage was advanced before pushing them. */
    override fun onChildResult(state: GameState, result: FrameResult, ctx: RuleContext): GameState = state

    private fun card(ctx: RuleContext): MythosCard = ctx.content.mythosCard(checkNotNull(card) { "no Mythos card drawn" })

    private fun draw(state: GameState, ctx: RuleContext): GameState {
        var s = state
        if (s.mythos.drawPile.isEmpty()) {
            if (setup || s.mythos.discard.isEmpty()) return s.popWith(Done, ctx)
            val (pile, rng) = s.rng.shuffled(s.mythos.discard)
            ctx.emit(MythosDeckReshuffled(pile.size))
            s = s.copy(rng = rng, mythos = s.mythos.copy(drawPile = pile, discard = emptyList()))
        }
        val drawn = s.mythos.drawPile.first()
        ctx.emit(MythosCardDrawn(drawn))
        s = s.copy(mythos = s.mythos.copy(drawPile = s.mythos.drawPile.drop(1)))
        if (setup && ctx.content.mythosCard(drawn).type == MythosType.RUMOR) {
            ctx.emit(MythosCardDiscarded(drawn))
            return s.discardMythos(drawn)
        }
        return s.replaceTop(copy(stage = Stage.GATE, card = drawn))
    }

    private fun gate(state: GameState, ctx: RuleContext): GameState {
        val location = card(ctx).gateLocation
        val next = state.replaceTop(copy(stage = Stage.CLUE))
        return when {
            location in state.board.elderSigns -> next.also { ctx.emit(NoGateOpened(location, GateBlocked.ELDER_SIGN)) }
            location in state.board.gates -> surge(next, location, ctx)
            state.scienceAt(location) -> next.also { ctx.emit(NoGateOpened(location, GateBlocked.SCIENCE)) }
            else -> next.openGate(location, ctx)
        }
    }

    /**
     * Monster surge: as many monsters as open gates or players, whichever is
     * more, spread as evenly as possible over the open gates — except a gate in
     * Kate Winthrop's location, where monsters can't appear.
     */
    private fun surge(state: GameState, location: AreaId, ctx: RuleContext): GameState {
        val monsters = max(state.board.gates.size, state.seatCount)
        ctx.emit(MonsterSurge(location, monsters))
        val gates = state.board.gates.keys.filterNot(state::scienceAt).sortedBy { it.value }
        if (gates.isEmpty()) return state
        return state.push(SurgeFrame(gates.associateWith { monsters / gates.size }, extra = monsters % gates.size))
    }

    private fun clue(state: GameState, ctx: RuleContext): GameState {
        val location = card(ctx).clueLocation
        val next = state.replaceTop(copy(stage = Stage.MOVE))
        if (location == null || location in state.board.gates) return next
        ctx.emit(ClueTokenPlaced(location))
        val placed = next.copy(board = next.board.withClues(location, next.board.cluesAt(location) + 1))
        val present = placed.seatsAt(location)
        if (present.isEmpty()) return placed
        val decides = present.singleOrNull() ?: placed.firstPlayerSeat
        return placed.copy(
            awaiting = ChooseInvestigatorPrompt(decides, ChooseInvestigatorReason.TAKE_CLUE, present.toSet(), mayDecline = true),
        )
    }

    private fun ability(state: GameState, ctx: RuleContext): GameState {
        val card = card(ctx)
        val mythos = state.mythos
        return when (card.type) {
            MythosType.HEADLINE -> {
                val resolved = MythosAbilities.headlines[card.id]?.invoke(state, ctx) ?: state
                ctx.emit(HeadlineResolved(card.id))
                resolved.discardMythos(card.id).popWith(Done, ctx)
            }
            MythosType.ENVIRONMENT -> {
                ctx.emit(EnvironmentEnteredPlay(card.id, mythos.environment))
                val replaced = state.copy(mythos = mythos.copy(environment = card.id))
                val old = mythos.environment
                (if (old == null) replaced else replaced.discardMythos(old)).popWith(Done, ctx)
            }
            MythosType.RUMOR -> if (mythos.rumor != null) {
                ctx.emit(MythosCardDiscarded(card.id))
                state.discardMythos(card.id).popWith(Done, ctx)
            } else {
                ctx.emit(RumorEnteredPlay(card.id))
                state.copy(mythos = mythos.copy(rumor = card.id)).popWith(Done, ctx)
            }
        }
    }

    private fun GameState.discardMythos(card: MythosCardId): GameState =
        copy(mythos = mythos.copy(discard = mythos.discard + card))
}
