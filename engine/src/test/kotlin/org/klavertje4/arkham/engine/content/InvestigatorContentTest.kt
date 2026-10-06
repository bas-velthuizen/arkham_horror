package org.klavertje4.arkham.engine.content

import io.kotest.matchers.shouldBe
import org.klavertje4.arkham.engine.TestGames.JOE
import org.klavertje4.arkham.engine.TestGames.KATE
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.model.Skills
import org.junit.jupiter.api.Test

class InvestigatorContentTest {

    @Test
    fun `Kate Winthrop matches her sheet`() {
        val kate = content.investigator(KATE)
        kate.name shouldBe "Kate Winthrop"
        kate.sanity shouldBe 6
        kate.stamina shouldBe 4
        kate.focus shouldBe 1
        kate.home shouldBe AreaId("science-building")
        kate.money shouldBe 7
        kate.clues shouldBe 2
        kate.noSetupClueAt shouldBe AreaId("science-building")
        kate.skills.skillsAt(SliderPositions(0, 0, 0)) shouldBe Skills(1, 5, 1, 3, 2, 4)
        kate.skills.skillsAt(SliderPositions(3, 3, 3)) shouldBe Skills(4, 2, 4, 0, 5, 1)
    }

    @Test
    fun `Joe Diamond matches his sheet`() {
        val joe = content.investigator(JOE)
        joe.sanity shouldBe 4
        joe.stamina shouldBe 6
        joe.focus shouldBe 3
        joe.home shouldBe AreaId("police-station")
        joe.money shouldBe 8
        joe.clues shouldBe 3
        joe.ability.id shouldBe AbilityId.HUNCHES
        joe.fixedItems shouldBe listOf("45-automatic")
        joe.skills.skillsAt(SliderPositions(0, 0, 0)) shouldBe Skills(3, 4, 2, 3, 0, 3)
        joe.skills.skillsAt(SliderPositions(3, 3, 3)) shouldBe Skills(6, 1, 5, 0, 3, 0)
    }

    @Test
    fun `every slider track trades one skill for its partner`() {
        for (investigator in content.investigators.values) {
            for (track in listOf(investigator.skills.speedSneak, investigator.skills.fightWill, investigator.skills.loreLuck)) {
                track.positions.zipWithNext().forEach { (left, right) ->
                    right.first shouldBe left.first + 1
                    right.second shouldBe left.second - 1
                }
            }
        }
    }
}
