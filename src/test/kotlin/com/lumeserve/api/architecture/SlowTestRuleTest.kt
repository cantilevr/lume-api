package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import org.junit.jupiter.api.Test

class SlowTestRuleTest {
    @Test
    fun `fails on a test that starts something slow with no tag, its own or inherited`() {
        // given
        val scope = Konsist.scopeFromDirectory("src/test/resources/architecture/slow-tests")

        // when
        val found = StructuralRules.slowTestsWithoutTag(scope)

        // then
        found.map { it.substringAfterLast('.') } shouldContainExactlyInAnyOrder
            listOf("UntaggedContextTest", "UntaggedContainerTest", "UntaggedWireMockTest")
    }
}
