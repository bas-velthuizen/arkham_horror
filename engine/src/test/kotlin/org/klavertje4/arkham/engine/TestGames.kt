package org.klavertje4.arkham.engine

import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.ContentVersion
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Skills

/** Test fixtures for building games without content or setup rules. */
object TestGames {

    fun investigator(
        skill: Int = 3,
        clues: Int = 0,
        blessing: Blessing = Blessing.NONE,
    ) = InvestigatorState(
        id = InvestigatorId("test-investigator"),
        skills = Skills(skill, skill, skill, skill, skill, skill),
        clues = clues,
        blessing = blessing,
    )

    fun newGame(
        seed: Long = 1L,
        investigators: List<InvestigatorState> = List(3) { investigator() },
    ): GameState = Engine.newGame(
        id = GameId("test"),
        seed = seed,
        investigators = investigators,
        content = ContentVersion("base@0.1"),
    ).first
}
