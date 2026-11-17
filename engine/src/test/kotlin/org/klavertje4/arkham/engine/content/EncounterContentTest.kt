package org.klavertje4.arkham.engine.content

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import org.klavertje4.arkham.engine.TestGames.content
import org.klavertje4.arkham.engine.model.AreaId
import org.junit.jupiter.api.Test

class EncounterContentTest {

    @Test
    fun `every neighborhood has a location deck with an encounter for each of its locations`() {
        for (neighborhood in content.board.neighborhoods) {
            val deck = content.locationDeck(neighborhood.id)
            deck.shouldNotBeEmpty()
            for (card in deck) card.encounters.keys shouldBe neighborhood.locations.toSet()
        }
    }

    @Test
    fun `every Other World matches at least one gate card`() {
        for (world in content.board.otherWorlds) {
            content.gateCards.values.any { it.color in world.encounterSymbols } shouldBe true
        }
    }

    @Test
    fun `St Mary's Hospital and Arkham Asylum have healing abilities`() {
        content.locationAbilities.keys shouldBe setOf(AreaId("st-marys-hospital"), AreaId("arkham-asylum"))
        val hospital = content.locationAbilities.getValue(AreaId("st-marys-hospital"))
        hospital.options.map { it.cost } shouldBe listOf(Amounts.NONE, Amounts(money = 2))
    }

    @Test
    fun `invalid encounter content reports every problem`() {
        val e = shouldThrow<ContentValidationException> { ContentLoader.load("invalid-encounters", fallback = "base") }
        e.errors shouldContainAll listOf(
            "location card 'bad-1' must have an encounter for each of [curiositie-shoppe, newspaper, train-station], has [newspaper, train-station]",
            "location card 'bad-1' at 'newspaper' uses 'returnToArkham', which only works in an Other World",
            "location card 'bad-1' at 'newspaper' check skill has invalid value 'COOKING'",
            "location card 'bad-1' at 'train-station' lose needs non-negative amounts, at least one positive",
            "location card 'bad-1' at 'train-station' choose needs at least two options",
            "gate card 'bad-gate' has an encounter for unknown Other World 'atlantis'",
            "gate card 'bad-gate' 'other' uses 'gateAppears', which only works in Arkham",
            "no gate card matches Other World 'city-of-the-great-race'",
            "location ability 'Bad' location 'northside-street' is not a location",
            "location ability 'Bad' option 1 can only cost money and clues",
        )
    }
}
