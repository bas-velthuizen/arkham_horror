package org.klavertje4.arkham.engine.rules

import io.kotest.assertions.withClue
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.klavertje4.arkham.engine.IllegalCommandException
import org.klavertje4.arkham.engine.TestGames
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.command.StopSpendingClues
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.MonsterMarkerId
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.prompt.ChooseAreaPrompt
import org.klavertje4.arkham.engine.prompt.ChooseAreaReason
import org.klavertje4.arkham.engine.prompt.ChooseInvestigatorPrompt
import org.klavertje4.arkham.engine.prompt.ChooseInvestigatorReason
import org.klavertje4.arkham.engine.prompt.CloseGatePrompt
import org.klavertje4.arkham.engine.prompt.FightOrEvadePrompt
import org.klavertje4.arkham.engine.prompt.MovePrompt
import org.klavertje4.arkham.engine.prompt.PendingPrompt
import org.klavertje4.arkham.engine.prompt.SealGatePrompt
import org.klavertje4.arkham.engine.prompt.SliderPrompt

/** Every prompt refuses a command that does not answer it. */
class CommandRejectionTest {

    private val area = AreaId("train-station")
    private val cultist = MonsterMarkerId("cultist-1")

    @Test
    fun `a command that does not answer the prompt is rejected`() {
        val areas = ChooseAreaPrompt(0, ChooseAreaReason.SURGE_EXTRA_MONSTER, setOf(area))
        val cases: List<Pair<Frame, PendingPrompt>> = listOf(
            SliderFrame(0, free = true) to SliderPrompt(0, SliderPositions(0, 0, 0), maxStops = null),
            MovementFrame(0) to MovePrompt(0, area, 1, emptySet()),
            UpkeepFrame(0) to areas,
            MeetMonstersFrame(0, area) to FightOrEvadePrompt(0, cultist, inCombat = false, canFlee = true),
            CombatFrame(0, cultist) to FightOrEvadePrompt(0, cultist, inCombat = true, canFlee = true),
            CloseGateFrame(0) to CloseGatePrompt(0, area, 0),
            CloseGateFrame(0, sealing = true) to SealGatePrompt(0, area),
            MythosFrame() to ChooseInvestigatorPrompt(0, ChooseInvestigatorReason.TAKE_CLUE, setOf(0), mayDecline = true),
            SurgeFrame(mapOf(area to 1), extra = 0) to areas,
            MonsterMovementFrame(emptySet(), emptySet()) to areas,
        )

        for ((frame, prompt) in cases) {
            val state = TestGames.state(phase = Phase.MOVEMENT).copy(stack = listOf(frame), awaiting = prompt)
            withClue(frame) {
                // StopSpendingClues answers only a skill check, which is not in this table.
                engine.apply(state, StopSpendingClues(0)).exceptionOrNull().shouldBeInstanceOf<IllegalCommandException>()
            }
        }
    }
}
