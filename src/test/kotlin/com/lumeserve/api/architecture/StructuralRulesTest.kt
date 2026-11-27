package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class StructuralRulesTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    fun `the code follows the rule`(rule: Rule) {
        rule.check(Konsist.scopeFromProduction()).shouldBeEmpty()
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    fun `the rule catches what breaks it, and only that`(rule: Rule) {
        val violations =
            rule.check(
                Konsist.scopeFromDirectory("src/test/resources/konsist/${rule.fixture}"),
            )

        violations shouldHaveSize rule.expected.size
        rule.expected.forEach { part -> violations.count { it.contains(part) } shouldBe 1 }
    }

    class Rule(
        private val name: String,
        val check: (KoScope) -> List<String>,
        val fixture: String,
        val expected: List<String>,
    ) {
        override fun toString() = name
    }

    companion object {
        @JvmStatic
        fun rules(): List<Rule> = all

        private val all =
            listOf(
                Rule(
                    "no module uses another's jOOQ classes",
                    StructuralRules::otherModulesJooq,
                    "jooq",
                    listOf("identity.internal.adapter.persistence.jooq.tables.People"),
                ),
                Rule(
                    "the domain imports nothing from application or adapter",
                    StructuralRules::domainImportsApplicationOrAdapter,
                    "domain",
                    listOf("JooqAccountRepository", "AccountStore"),
                ),
                Rule(
                    "the core imports neither Spring web nor jOOQ",
                    StructuralRules::coreImportsSpringWebOrJooq,
                    "core",
                    listOf("org.jooq.DSLContext", "ResponseEntity", "GetMapping"),
                ),
                Rule(
                    "ids and single values are value classes",
                    StructuralRules::notValueClasses,
                    "values",
                    listOf("shared.AccountId", "shared.Email", "domain.AccountName"),
                ),
                Rule(
                    "dependencies come through the constructor",
                    StructuralRules::fieldInjection,
                    "injection",
                    listOf(": clock", ": events"),
                ),
                Rule(
                    "time comes from the injected clock",
                    StructuralRules::systemClockReads,
                    "clock",
                    listOf(
                        "Instant.now()",
                        "LocalDate.now()",
                        "System.currentTimeMillis(",
                        "Clock.systemUTC(",
                    ),
                ),
                Rule(
                    "an id prints its kind and its UUID",
                    StructuralRules::idsWithoutKind,
                    "ids",
                    listOf("PersonId", "SessionId", "CommandId"),
                ),
                Rule(
                    "signatures use read-only collections",
                    StructuralRules::mutableCollectionsInSignatures,
                    "collections",
                    listOf(
                        "ids: MutableList",
                        "byId: HashMap",
                        "add(MutableSet",
                        "copy(ArrayList",
                        "Reader(names",
                    ),
                ),
            )
    }
}
