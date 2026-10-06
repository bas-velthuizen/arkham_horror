package org.klavertje4.arkham.engine.model

import kotlin.math.abs

/** The six investigator skills, each a dice pool for checks. */
enum class Skill { SPEED, SNEAK, FIGHT, WILL, LORE, LUCK }

/**
 * What a check tests. The six base skills test themselves; the four **special
 * checks** reuse a base skill (`docs/01-rules-and-entities.md` §4): bonuses to
 * the base skill apply to the special check, but bonuses to only the special
 * check don't apply to the base skill. Callers fold any such bonuses into the
 * check's modifier.
 */
enum class CheckKind(val baseSkill: Skill) {
    SPEED(Skill.SPEED),
    SNEAK(Skill.SNEAK),
    FIGHT(Skill.FIGHT),
    WILL(Skill.WILL),
    LORE(Skill.LORE),
    LUCK(Skill.LUCK),
    EVADE(Skill.SNEAK),
    HORROR(Skill.WILL),
    COMBAT(Skill.FIGHT),
    SPELL(Skill.LORE),
}

/**
 * An investigator's current skill values, as read off the skill sliders
 * ([SkillSheet.skillsAt]). Item and card bonuses are added on top by the rules
 * that use them.
 */
data class Skills(
    val speed: Int,
    val sneak: Int,
    val fight: Int,
    val will: Int,
    val lore: Int,
    val luck: Int,
) {
    init {
        require(listOf(speed, sneak, fight, will, lore, luck).all { it >= 0 }) {
            "skill values cannot be negative: $this"
        }
    }

    operator fun get(skill: Skill): Int = when (skill) {
        Skill.SPEED -> speed
        Skill.SNEAK -> sneak
        Skill.FIGHT -> fight
        Skill.WILL -> will
        Skill.LORE -> lore
        Skill.LUCK -> luck
    }
}

/**
 * One slider track pairing two skills: four positions, each giving a value for
 * the upper skill ([first]) and the lower one ([second]). Moving the slider
 * raises one skill and lowers its partner.
 */
data class SliderTrack(val positions: List<Pair<Int, Int>>) {
    init {
        require(positions.size == POSITIONS) { "a slider track has $POSITIONS positions, got ${positions.size}" }
    }

    fun first(position: Int): Int = positions[position].first

    fun second(position: Int): Int = positions[position].second

    companion object {
        const val POSITIONS = 4
    }
}

/** The three slider tracks printed on an investigator sheet. */
data class SkillSheet(
    val speedSneak: SliderTrack,
    val fightWill: SliderTrack,
    val loreLuck: SliderTrack,
) {
    fun skillsAt(sliders: SliderPositions) = Skills(
        speed = speedSneak.first(sliders.speedSneak),
        sneak = speedSneak.second(sliders.speedSneak),
        fight = fightWill.first(sliders.fightWill),
        will = fightWill.second(sliders.fightWill),
        lore = loreLuck.first(sliders.loreLuck),
        luck = loreLuck.second(sliders.loreLuck),
    )
}

/**
 * Where the three sliders sit, each a position `0..3` on its [SliderTrack]
 * (0 = leftmost: lowest upper skill, highest lower skill).
 */
data class SliderPositions(
    val speedSneak: Int,
    val fightWill: Int,
    val loreLuck: Int,
) {
    init {
        require(listOf(speedSneak, fightWill, loreLuck).all { it in 0 until SliderTrack.POSITIONS }) {
            "slider positions must be 0..${SliderTrack.POSITIONS - 1}: $this"
        }
    }

    /** Total stops moved to get from here to [other] — what Focus limits in Upkeep. */
    fun stopsTo(other: SliderPositions): Int =
        abs(speedSneak - other.speedSneak) + abs(fightWill - other.fightWill) + abs(loreLuck - other.loreLuck)
}

/**
 * Blessed / Cursed status. An investigator can't be both — gaining one while
 * holding the other cancels it — so a single value models it.
 *
 * @property successThreshold the lowest die face that counts as a success
 */
enum class Blessing(val successThreshold: Int) {
    NONE(5),
    BLESSED(4),
    CURSED(6),
    ;

    fun isSuccess(die: Int): Boolean = die >= successThreshold
}
