package org.klavertje4.arkham.engine.model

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
 * An investigator's current skill values. Step 3 derives these from the skill
 * sliders; until then they are set directly.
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
