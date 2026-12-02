package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.Amounts
import org.klavertje4.arkham.engine.content.Investigator
import org.klavertje4.arkham.engine.event.BlessingChanged
import org.klavertje4.arkham.engine.event.Fate
import org.klavertje4.arkham.engine.event.InvestigatorDelayed
import org.klavertje4.arkham.engine.event.InvestigatorFateMet
import org.klavertje4.arkham.engine.event.InvestigatorMoved
import org.klavertje4.arkham.engine.event.LostInTimeAndSpace
import org.klavertje4.arkham.engine.event.ResourcesGained
import org.klavertje4.arkham.engine.event.ResourcesLost
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SliderPositions
import kotlin.math.max
import kotlin.math.min

/*
 * Rules that change one investigator, shared by encounters, location abilities
 * and monsters: gaining and losing resources, the fates at 0 Sanity or Stamina
 * (`docs/01-rules-and-entities.md` §4, status effects & fates), delay,
 * Blessed / Cursed and being lost in time and space.
 */

/** Where an insane investigator wakes up. */
val ARKHAM_ASYLUM = AreaId("arkham-asylum")

/** Where an unconscious investigator wakes up. */
val ST_MARYS_HOSPITAL = AreaId("st-marys-hospital")

const val ALL_DEVOURED = "every investigator has been devoured"

/** The investigator in [seat] gains [amounts]; Sanity and Stamina stop at their maximum. */
fun GameState.gain(seat: Int, amounts: Amounts, ctx: RuleContext): GameState {
    val before = investigator(seat)
    val sanity = min(amounts.sanity, before.maxSanity - before.sanity)
    val stamina = min(amounts.stamina, before.maxStamina - before.stamina)
    ctx.emit(ResourcesGained(seat, amounts.money, amounts.clues, sanity, stamina))
    return updateInvestigator(seat) {
        it.copy(
            money = it.money + amounts.money,
            clues = it.clues + amounts.clues,
            sanity = it.sanity + sanity,
            stamina = it.stamina + stamina,
        )
    }
}

/** The investigator in [seat] regains all their Sanity and/or Stamina. */
fun GameState.restore(seat: Int, sanity: Boolean, stamina: Boolean, ctx: RuleContext): GameState {
    val investigator = investigator(seat)
    val amounts = Amounts(
        sanity = if (sanity) investigator.maxSanity - investigator.sanity else 0,
        stamina = if (stamina) investigator.maxStamina - investigator.stamina else 0,
    )
    return gain(seat, amounts, ctx)
}

/**
 * The investigator in [seat] loses [amounts] all at once; nothing goes below
 * zero. Reaching 0 Sanity or Stamina brings a [Fate] ([meetFate]), which is
 * returned so the rule that caused it can stop: the investigator has no more
 * encounters this turn.
 */
fun GameState.lose(seat: Int, amounts: Amounts, ctx: RuleContext): Pair<GameState, Fate?> {
    val before = investigator(seat)
    val lost = Amounts(
        money = min(amounts.money, before.money),
        clues = min(amounts.clues, before.clues),
        sanity = min(amounts.sanity, before.sanity),
        stamina = min(amounts.stamina, before.stamina),
    )
    ctx.emit(ResourcesLost(seat, lost.money, lost.clues, lost.sanity, lost.stamina))
    val after = updateInvestigator(seat) {
        it.copy(
            money = it.money - lost.money,
            clues = it.clues - lost.clues,
            sanity = it.sanity - lost.sanity,
            stamina = it.stamina - lost.stamina,
        )
    }
    return after.meetFate(seat, ctx)
}

/**
 * Resolves the fate of the investigator in [seat] if their Sanity or Stamina
 * is 0, returning it (or null if both are positive):
 *
 * - **both** at 0 — **devoured**: out of play, discarding every clue token and
 *   all money; the player picks a replacement in the next Upkeep. If every
 *   seat is devoured and no investigator is left to replace them, the
 *   investigators lose;
 * - **outside Arkham** — **lost in time and space**, delayed, with at least
 *   1 Sanity and 1 Stamina;
 * - **0 Sanity** in Arkham — **insane**: to Arkham Asylum with 1 Sanity;
 * - **0 Stamina** in Arkham — **unconscious**: to St. Mary's Hospital with
 *   1 Stamina.
 *
 * In the final battle every fate devours, and there are no replacements.
 *
 * Except when devoured, half the clue tokens (rounded down) are discarded.
 * Discarding items and retainers arrives with the card decks.
 */
fun GameState.meetFate(seat: Int, ctx: RuleContext): Pair<GameState, Fate?> {
    val investigator = investigator(seat)
    if (investigator.sanity > 0 && investigator.stamina > 0) return this to null
    if (phase == Phase.FINAL_BATTLE) return devour(seat, ctx) to Fate.DEVOURED
    val fate = when {
        investigator.sanity == 0 && investigator.stamina == 0 -> Fate.DEVOURED
        !ctx.content.board.isArkham(investigator.position) -> Fate.LOST_IN_TIME_AND_SPACE
        investigator.sanity == 0 -> Fate.INSANE
        else -> Fate.UNCONSCIOUS
    }
    if (fate == Fate.DEVOURED) return devour(seat, ctx) to fate
    val discarded = investigator.clues / 2
    val to = when (fate) {
        Fate.LOST_IN_TIME_AND_SPACE -> ctx.content.board.lostInTimeAndSpace
        Fate.INSANE -> ARKHAM_ASYLUM
        else -> ST_MARYS_HOSPITAL
    }
    ctx.emit(InvestigatorFateMet(seat, fate, discarded, to))
    val after = updateInvestigator(seat) {
        val kept = it.copy(clues = it.clues - discarded, position = to, explored = false, fateThisTurn = true)
        when (fate) {
            Fate.LOST_IN_TIME_AND_SPACE -> kept.copy(sanity = max(1, it.sanity), stamina = max(1, it.stamina), delayed = true)
            Fate.INSANE -> kept.copy(sanity = 1)
            else -> kept.copy(stamina = 1)
        }
    }
    return (if (fate == Fate.LOST_IN_TIME_AND_SPACE) after.yigAngered(ctx) else after) to fate
}

/**
 * The investigator in [seat] is devoured. If that leaves nobody in play and
 * nobody to come (no spare, or the final battle), the investigators lose.
 */
fun GameState.devour(seat: Int, ctx: RuleContext): GameState {
    val investigator = investigator(seat)
    ctx.emit(InvestigatorFateMet(seat, Fate.DEVOURED, investigator.clues, investigator.position))
    val after = updateInvestigator(seat) {
        it.copy(clues = 0, money = 0, devoured = true, delayed = false, explored = false, fateThisTurn = true, blessing = Blessing.NONE)
    }.copy(devoured = devoured + investigator.id)
    if (after.seatsInPlay.isEmpty() && (phase == Phase.FINAL_BATTLE || after.spareInvestigators(ctx).isEmpty())) {
        after.endInDefeat(ALL_DEVOURED, ctx)
    }
    return after
}

/** Investigators in content that are neither in play nor devoured: those a devoured investigator's player may pick. */
fun GameState.spareInvestigators(ctx: RuleContext): List<InvestigatorId> =
    (ctx.content.investigators.keys - investigators.map { it.id }.toSet() - devoured).sortedBy { it.value }

/**
 * A new investigator as printed on their [sheet]: at home with full Sanity and
 * Stamina, the sheet's money, clues and ability, sliders at the left until
 * placed. Starting possessions arrive with the card decks.
 */
fun startingState(sheet: Investigator) = InvestigatorState(
    id = sheet.id,
    sheet = sheet.skills,
    sliders = SliderPositions(0, 0, 0),
    focus = sheet.focus,
    maxSanity = sheet.sanity,
    maxStamina = sheet.stamina,
    money = sheet.money,
    clues = sheet.clues,
    position = sheet.home,
    ability = sheet.ability.id,
)

/** The investigator in [seat] is delayed: they skip their next movement. */
fun GameState.delay(seat: Int, ctx: RuleContext): GameState {
    ctx.emit(InvestigatorDelayed(seat))
    return updateInvestigator(seat) { it.copy(delayed = true) }
}

/**
 * The investigator in [seat] becomes [blessing] (Blessed or Cursed). Gaining
 * one while holding the other discards both.
 */
fun GameState.bless(seat: Int, blessing: Blessing, ctx: RuleContext): GameState {
    require(blessing != Blessing.NONE) { "use Blessed or Cursed" }
    val current = investigator(seat).blessing
    val next = if (current == Blessing.NONE || current == blessing) blessing else Blessing.NONE
    ctx.emit(BlessingChanged(seat, next))
    return updateInvestigator(seat) { it.copy(blessing = next) }
}

/** The investigator in [seat] is lost in time and space, and delayed. */
fun GameState.loseInTimeAndSpace(seat: Int, ctx: RuleContext): GameState {
    val lost = ctx.content.board.lostInTimeAndSpace
    ctx.emit(InvestigatorMoved(seat, investigator(seat).position, lost))
    ctx.emit(LostInTimeAndSpace(seat))
    return updateInvestigator(seat) { it.copy(position = lost, delayed = true, explored = false) }.yigAngered(ctx)
}
