package org.klavertje4.arkham.engine.model

/**
 * How a game ended. `null` on [GameState.outcome] until [Phase.GAME_OVER].
 *
 * The three victory kinds mirror `docs/01-rules-and-entities.md` §2:
 * - [VictoryKind.CLOSE_GATES] — last open gate closed with enough gate trophies;
 * - [VictoryKind.SEAL_GATES] — six elder signs on the board;
 * - [VictoryKind.BANISH] — the Ancient One awoke and lost the final battle.
 *
 * The win/lose conditions themselves land in build-order steps 7–8; this
 * skeleton only defines the shape.
 */
sealed interface Outcome {

    data class Victory(val kind: VictoryKind) : Outcome

    data class Defeat(val reason: String) : Outcome
}

enum class VictoryKind { CLOSE_GATES, SEAL_GATES, BANISH }
