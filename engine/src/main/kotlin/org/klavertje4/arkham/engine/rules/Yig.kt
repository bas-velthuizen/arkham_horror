package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.Monster
import org.klavertje4.arkham.engine.content.Rating
import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.MonsterId
import org.klavertje4.arkham.engine.model.MonsterMarkerId

/*
 * Yig's rules while he sleeps; his battle rules are in [FinalBattleFrame].
 *
 * shortcut: Yig is the only Ancient One, so his rules are plain Kotlin — a second
 * one needs handlers keyed by id, like MythosAbilities.
 */

private val CULTIST = MonsterId("cultist")

/** Yig's worshippers: Cultists fight with these numbers instead of their printed ones. */
private val YIG_CULTIST_COMBAT = Rating(modifier = 0, damage = 4)

/** The monster on [marker], with the Ancient One's changes to its worshippers. */
fun GameState.monster(marker: MonsterMarkerId, ctx: RuleContext): Monster {
    val monster = ctx.content.monster(marker)
    return if (ancientOne == AncientOneId.YIG && monster.id == CULTIST) monster.copy(combat = YIG_CULTIST_COMBAT) else monster
}

/** Yig's Anger: a doom token when [monster] is defeated and it is a Cultist. */
fun GameState.yigAngeredByDefeat(monster: Monster, ctx: RuleContext): GameState =
    if (monster.id == CULTIST) yigAngered(ctx) else this

/** Yig's Anger: a doom token, which may awaken him. Also called when an investigator is lost in time and space. */
fun GameState.yigAngered(ctx: RuleContext): GameState =
    if (ancientOne == AncientOneId.YIG) addDoom(ctx) else this
