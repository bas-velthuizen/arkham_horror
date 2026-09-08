package org.klavertje4.arkham.engine.content

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.klavertje4.arkham.engine.model.AreaId
import org.junit.jupiter.api.Test

class BoardContentTest {

    private val content = ContentLoader.load("base")
    private val board get() = content.board

    @Test
    fun `base content set loads and validates`() {
        content.version.value shouldBe "base@0.1"
    }

    @Test
    fun `board has nine neighborhoods each with a street and 2-3 locations`() {
        board.neighborhoods.size shouldBe 9
        board.neighborhoods.forEach { nb ->
            board.area(nb.street).kind shouldBe AreaKind.STREET
            nb.locations.size shouldBeGreaterThanOrEqual 2
            nb.locations.forEach { board.area(it).kind shouldBe AreaKind.LOCATION }
        }
    }

    @Test
    fun `board has eight Other Worlds with two areas and at least one symbol each`() {
        board.otherWorlds.size shouldBe 8
        board.otherWorlds.forEach { ow ->
            board.area(ow.area1).kind shouldBe AreaKind.OTHER_WORLD
            board.area(ow.area2).kind shouldBe AreaKind.OTHER_WORLD
            ow.encounterSymbols.isNotEmpty() shouldBe true
        }
        board.otherWorld(org.klavertje4.arkham.engine.model.OtherWorldId("abyss"))
            .encounterSymbols shouldContainExactlyInAnyOrder setOf(EncounterSymbol.BLUE, EncounterSymbol.RED)
    }

    @Test
    fun `the three city-limit areas exist`() {
        val kinds = board.areas.map { it.kind }
        kinds shouldContain AreaKind.SKY
        kinds shouldContain AreaKind.OUTSKIRTS
        kinds shouldContain AreaKind.LOST_IN_TIME_AND_SPACE
    }

    @Test
    fun `every edge endpoint resolves to a known area`() {
        val ids = board.areas.mapTo(mutableSetOf()) { it.id }
        board.edges.forEach { e ->
            ids shouldContain e.from
            ids shouldContain e.to
        }
    }

    @Test
    fun `street adjacency is symmetric and links streets to their locations`() {
        val northside = board.neighborhood(
            org.klavertje4.arkham.engine.model.NeighborhoodId("northside"),
        )
        // every location in a neighborhood is one step from its street, both ways
        northside.locations.forEach { loc ->
            board.neighbors(northside.street) shouldContain loc
            board.neighbors(loc) shouldContain northside.street
        }
        // Northside street connects to Downtown street (a declared connection)
        board.neighbors(northside.street) shouldContain AreaId("downtown-street")
    }

    @Test
    fun `unstable locations are exposed and non-empty`() {
        board.unstableLocations.map { it.name } shouldContain "Independence Square"
        board.unstableLocations.size shouldBeGreaterThanOrEqual 1
    }

    @Test
    fun `content registry memoizes`() {
        ContentRegistry.clear()
        val a = ContentRegistry.load("base")
        val b = ContentRegistry.load("base")
        (a === b) shouldBe true
    }
}
