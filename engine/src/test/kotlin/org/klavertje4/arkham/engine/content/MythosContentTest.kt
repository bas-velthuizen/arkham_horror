package org.klavertje4.arkham.engine.content

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.klavertje4.arkham.engine.TestGames.JOE
import org.klavertje4.arkham.engine.TestGames.KATE
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.TestGames.engine
import org.klavertje4.arkham.engine.model.AncientOneId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.GameId
import org.junit.jupiter.api.Test

class MythosContentTest {

    @Test
    fun `the base set has 60 monster markers, 5 of them mask monsters`() {
        content.monsterMarkers.size shouldBe 60
        content.monsterMarkers.values.count { it.mask } shouldBe 5
    }

    @Test
    fun `Yig's monster cup holds every marker except the masks`() {
        val (state, _) = engine.newGame(GameId("test"), 1L, listOf(KATE, JOE))
        state.ancientOne shouldBe AncientOneId.YIG
        state.monsterCup.size shouldBe 55
        state.monsterCup.none { content.monster(it).mask } shouldBe true
    }

    @Test
    fun `there are 16 gate markers, two to each Other World`() {
        content.gateMarkers.size shouldBe 16
        content.gateMarkers.values.groupingBy { it.otherWorld }.eachCount().values.toSet() shouldBe setOf(2)
    }

    @Test
    fun `Yig's doom track has 10 spaces`() {
        content.ancientOne(AncientOneId.YIG).doomTrack shouldBe 10
    }

    @Test
    fun `every street has exactly one black and one white monster exit`() {
        // normal and fast monster movement relies on this
        for (street in content.board.areas.filter { it.kind == AreaKind.STREET }) {
            for (arrow in MovementArrow.entries) {
                content.board.monsterMoveTargets(street.id, arrow).size shouldBe 1
            }
        }
    }

    @Test
    fun `the three shops close at terror 3, 6 and 9`() {
        content.board.closingAtTerror(3) shouldBe listOf(AreaId("general-store"))
        content.board.closingAtTerror(6) shouldBe listOf(AreaId("curiositie-shoppe"))
        content.board.closingAtTerror(9) shouldBe listOf(AreaId("ye-olde-magick-shoppe"))
        content.board.closingAtTerror(4).shouldBeEmpty()
    }
}
