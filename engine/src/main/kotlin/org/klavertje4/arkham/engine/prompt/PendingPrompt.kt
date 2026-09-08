package org.klavertje4.arkham.engine.prompt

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
 * No concrete prompts exist yet — the first one (the skill-check dialog) arrives
 * with build-order step 2. This skeleton has no phase that blocks.
 */
sealed interface PendingPrompt {
    val seat: Int
}
