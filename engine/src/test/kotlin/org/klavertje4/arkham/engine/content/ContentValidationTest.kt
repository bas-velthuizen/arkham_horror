package org.klavertje4.arkham.engine.content

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContain
import org.junit.jupiter.api.Test

/** Invalid content sets live under `src/test/resources/content/invalid-*`. */
class ContentValidationTest {

    @Test
    fun `a board without Lost in Time and Space reports every collected error`() {
        val e = shouldThrow<ContentValidationException> { ContentLoader.load("invalid-no-lost-in-time") }
        e.errors shouldContain "expected exactly one LOST_IN_TIME_AND_SPACE area, found 0"
        e.errors shouldContain "expected 9 neighborhoods, found 0"
    }

    @Test
    fun `a board with two Lost in Time and Space areas is a validation error`() {
        val e = shouldThrow<ContentValidationException> { ContentLoader.load("invalid-two-lost-in-time") }
        e.errors shouldContain "expected exactly one LOST_IN_TIME_AND_SPACE area, found 2"
    }
}
