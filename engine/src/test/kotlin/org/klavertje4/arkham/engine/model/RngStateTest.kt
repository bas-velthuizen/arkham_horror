package org.klavertje4.arkham.engine.model

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.math.abs
import org.junit.jupiter.api.Test

class RngStateTest {

    @Test
    fun `same seed reproduces the same sequence`() {
        val a = generateSequence(RngState.seeded(1926L)) { it.nextLong().second }
            .take(50).map { it.nextLong().first }.toList()
        val b = generateSequence(RngState.seeded(1926L)) { it.nextLong().second }
            .take(50).map { it.nextLong().first }.toList()
        a shouldBe b
    }

    @Test
    fun `different seeds diverge immediately`() {
        val a = RngState.seeded(1L).nextLong().first
        val b = RngState.seeded(2L).nextLong().first
        a shouldNotBe b
    }

    @Test
    fun `rollDice is reproducible and in range`() {
        val (first, _) = RngState.seeded(42L).rollDice(100)
        val (second, _) = RngState.seeded(42L).rollDice(100)
        first shouldBe second
        first.forEach { it shouldBeInRange 1..6 }
        first.size shouldBe 100
    }

    @Test
    fun `rolling zero dice yields an empty list and an unchanged state`() {
        val rng = RngState.seeded(7L)
        val (dice, next) = rng.rollDice(0)
        dice shouldBe emptyList()
        next shouldBe rng
    }

    @Test
    fun `nextInt stays within bounds`() {
        var rng = RngState.seeded(99L)
        repeat(1_000) {
            val (v, next) = rng.nextInt(13)
            v shouldBeInRange 0..12
            rng = next
        }
    }

    @Test
    fun `shuffled is a permutation of its input and reproducible`() {
        val input = (1..20).toList()
        val (a, _) = RngState.seeded(5L).shuffled(input)
        val (b, _) = RngState.seeded(5L).shuffled(input)

        a shouldContainExactlyInAnyOrder input
        a shouldBe b
        // seed 5 must not leave the deck untouched (vanishingly unlikely)
        a shouldNotBe input
    }

    @Test
    fun `split produces streams that differ from each other and the parent`() {
        val (branch, continuation) = RngState.seeded(2024L).split()
        val branchDraw = branch.nextLong().first
        val continuationDraw = continuation.nextLong().first
        val parentDraw = RngState.seeded(2024L).nextLong().first

        branchDraw shouldNotBe continuationDraw
        branchDraw shouldNotBe parentDraw
    }

    @Test
    fun `die faces are roughly uniform over many rolls`() {
        var rng = RngState.seeded(1234L)
        val counts = IntArray(7)
        val rolls = 60_000
        repeat(rolls) {
            val (die, next) = rng.rollDie()
            counts[die]++
            rng = next
        }
        val expected = rolls / 6.0
        for (face in 1..6) {
            counts[face] shouldBeGreaterThan 0
            // within 5% of expected — SplitMix64 is comfortably better than this
            (abs(counts[face] - expected) / expected) shouldBeLessThan 0.05
        }
    }
}
