package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test

class QualifiedNameRuleTest {
    @Test
    fun `fails on a qualified name in code, but not in imports, strings, comments or jOOQ`() {
        // given
        val scope = Konsist.scopeFromDirectory("src/test/resources/architecture/qualified-names")

        // when
        val found = StructuralRules.qualifiedNames(scope)

        // then
        found.map { it.substringAfter("Shelf.kt") } shouldContainExactly
            listOf(":19: java.time.Duration", ":22: java.time.Duration", ":24: kotlin.Result")
    }
}
