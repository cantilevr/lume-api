package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import org.junit.jupiter.api.Test

class IntegrationTestRuleTest {
    @Test
    fun `fails on an integration test not marked, itself or by a class it extends`() {
        // given
        val scope = Konsist.scopeFromDirectory("src/test/resources/architecture/integration-tests")

        // when
        val found = StructuralRules.integrationTestsNotMarked(scope)

        // then
        found.map { it.substringAfterLast('.') } shouldContainExactlyInAnyOrder
            listOf("UnmarkedContextTest", "UnmarkedContainerTest", "UnmarkedWireMockTest")
    }
}
