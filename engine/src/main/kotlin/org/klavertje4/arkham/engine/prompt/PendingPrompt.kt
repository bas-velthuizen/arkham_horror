package org.klavertje4.arkham.engine.prompt

import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.SliderPositions

/**
 * What player input the engine is currently blocked on.
 *
 * When [org.klavertje4.arkham.engine.model.GameState.awaiting] is non-null the
 * engine cannot auto-advance: exactly one seat must submit a matching
 * [org.klavertje4.arkham.engine.command.Command]. When it is null, `Engine.run`
 * fast-forwards through automatic steps until the next decision point or the
 * end of the game.
 *
 * Every concrete prompt carries:
 * - [seat] — who must decide (usually the active investigator, sometimes the
 *   first player for shared choices like clue-token assignment);
 * - a discriminated type (the subclass), and
 * - the **legal option space** for that decision, so the client can render the
 *   affordance without re-deriving the rules (e.g. the reachable areas for a
 *   movement prompt, the monster and whether fleeing is allowed for a
 *   fight-or-evade prompt).
 *
 * Prompts are raised by the top frame of the resolution stack
 * ([org.klavertje4.arkham.engine.rules.Frame]).
 */
sealed interface PendingPrompt {
    val seat: Int
}

/**
 * The skill-check dialog: after the roll, the investigator may spend clue tokens
 * one at a time for an extra die each. Answered by
 * [org.klavertje4.arkham.engine.command.SpendClue] or
 * [org.klavertje4.arkham.engine.command.StopSpendingClues].
 *
 * Raised only while spending can help — the check is still failing — unless the
 * check counts extra successes (final battle), and only while the investigator
 * has clues.
 *
 * @property dice           every die rolled so far, including clue dice
 * @property successes      successes so far
 * @property difficulty     successes needed to pass
 * @property cluesAvailable clue tokens the investigator holds (≥ 1)
 */
data class SpendCluePrompt(
    override val seat: Int,
    val kind: CheckKind,
    val dice: List<Int>,
    val successes: Int,
    val difficulty: Int,
    val cluesAvailable: Int,
) : PendingPrompt

/**
 * Place the skill sliders, answered by
 * [org.klavertje4.arkham.engine.command.SetSliders].
 *
 * @property current  where the sliders are now
 * @property maxStops how many stops in total they may move (the investigator's
 *                    Focus), or null to place them freely (setup)
 */
data class SliderPrompt(
    override val seat: Int,
    val current: SliderPositions,
    val maxStops: Int?,
) : PendingPrompt

/**
 * Arkham movement: step to an adjacent area
 * ([org.klavertje4.arkham.engine.command.MoveTo]) or stop
 * ([org.klavertje4.arkham.engine.command.EndMovement]).
 *
 * @property pointsLeft movement points remaining (≥ 1)
 * @property reachable  areas one step away that may be entered
 */
data class MovePrompt(
    override val seat: Int,
    val position: AreaId,
    val pointsLeft: Int,
    val reachable: Set<AreaId>,
) : PendingPrompt

/** Why a [ChooseAreaPrompt] was raised. */
enum class ChooseAreaReason {
    /** Returning from an Other World with several open gates leading back. */
    RETURN_FROM_OTHER_WORLD,

    /** Leaving Lost in Time and Space for any Arkham location or street. */
    RETURN_FROM_LOST_IN_TIME_AND_SPACE,

    /**
     * A monster surge can't split evenly: the first player picks a gate that
     * gets one of the extra monsters (asked once per extra monster).
     */
    SURGE_EXTRA_MONSTER,

    /**
     * A moving monster has several equally good destinations (a flying monster
     * choosing between investigators with the same Sneak, a Hound of Tindalos
     * between equally near investigators); the first player picks one.
     */
    MONSTER_DESTINATION,
}

/**
 * Pick an area to be placed in, answered by
 * [org.klavertje4.arkham.engine.command.ChooseArea].
 */
data class ChooseAreaPrompt(
    override val seat: Int,
    val reason: ChooseAreaReason,
    val choices: Set<AreaId>,
) : PendingPrompt

/** Why a [ChooseInvestigatorPrompt] was raised. */
enum class ChooseInvestigatorReason {
    /**
     * A Mythos clue token landed where investigators stand: who takes it, if
     * anyone? Asked of the lone investigator there, or of the first player when
     * there are several.
     */
    TAKE_CLUE,
}

/**
 * Pick one investigator (by seat), answered by
 * [org.klavertje4.arkham.engine.command.ChooseInvestigator] — or, if
 * [mayDecline], nobody, answered by
 * [org.klavertje4.arkham.engine.command.ChooseNoInvestigator].
 */
data class ChooseInvestigatorPrompt(
    override val seat: Int,
    val reason: ChooseInvestigatorReason,
    val choices: Set<Int>,
    val mayDecline: Boolean,
) : PendingPrompt

/** Why a [ChooseOptionPrompt] was raised. */
enum class ChooseOptionReason {
    /** An encounter offers a choice ("you may pay $2 to …"). */
    ENCOUNTER,

    /** At a location with a special ability: have an encounter, or use the ability. */
    ENCOUNTER_OR_LOCATION_ABILITY,
}

/**
 * Pick one of [options] by index, answered by
 * [org.klavertje4.arkham.engine.command.ChooseOption]. Only options the
 * investigator can pay for are listed.
 *
 * @property options the labels to show, in order
 */
data class ChooseOptionPrompt(
    override val seat: Int,
    val reason: ChooseOptionReason,
    val options: List<String>,
) : PendingPrompt

/**
 * The player of a devoured investigator picks a new one, answered by
 * [org.klavertje4.arkham.engine.command.ChooseNewInvestigator].
 *
 * @property choices the investigators neither in play nor devoured
 */
data class ChooseNewInvestigatorPrompt(
    override val seat: Int,
    val choices: List<InvestigatorId>,
) : PendingPrompt

/**
 * An investigator faces [monster]: answered by
 * [org.klavertje4.arkham.engine.command.Fight] or
 * [org.klavertje4.arkham.engine.command.Evade].
 *
 * @property inCombat false when meeting the monster during movement (an Evade
 *                    check avoids combat); true in combat (an Evade check flees)
 * @property canFlee  whether [org.klavertje4.arkham.engine.command.Evade] is
 *                    allowed (not in combat with an Ambush monster)
 */
data class FightOrEvadePrompt(
    override val seat: Int,
    val monster: MonsterMarkerId,
    val inCombat: Boolean,
    val canFlee: Boolean,
) : PendingPrompt

/**
 * May the investigator try to close the gate on [location]? Answered by
 * [org.klavertje4.arkham.engine.command.AttemptCloseGate], or declined with
 * [org.klavertje4.arkham.engine.command.EndPhaseAction].
 *
 * @property modifier the gate marker's modifier to the Lore or Fight check
 */
data class CloseGatePrompt(
    override val seat: Int,
    val location: AreaId,
    val modifier: Int,
) : PendingPrompt

/**
 * The gate on [location] was just closed and the investigator can afford to seal
 * it: answered by [org.klavertje4.arkham.engine.command.SealWithClues], or
 * declined with [org.klavertje4.arkham.engine.command.EndPhaseAction].
 */
data class SealGatePrompt(
    override val seat: Int,
    val location: AreaId,
) : PendingPrompt
