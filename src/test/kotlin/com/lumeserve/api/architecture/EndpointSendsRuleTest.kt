package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test

class EndpointSendsRuleTest {
    @Test
    fun `fails on an endpoint without @Sends, but not on one kept out of the spec`() {
        // given
        val scope = Konsist.scopeFromDirectory("src/test/resources/architecture/endpoint-sends")

        // when
        val found = StructuralRules.endpointsNotNamingWhatTheySend(scope)

        // then
        found.map { it.substringAfter(": ") } shouldContainExactly listOf("list")
    }
}
