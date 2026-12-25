package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import io.kotest.matchers.collections.shouldBeEmpty
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class StructuralRulesTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    fun `the code follows the rule`(rule: Rule) {
        rule.check(Konsist.scopeFromProduction()).shouldBeEmpty()
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("testRules")
    fun `the tests follow the rule`(rule: Rule) {
        rule.check(Konsist.scopeFromTest().slice { FIXTURES !in it.path }).shouldBeEmpty()
    }

    class Rule(
        private val name: String,
        val check: (KoScope) -> List<String>,
    ) {
        override fun toString() = name
    }

    companion object {
        private const val FIXTURES = "/src/test/resources/"

        @JvmStatic
        fun rules(): List<Rule> =
            listOf(
                Rule(
                    "no module uses another's jOOQ classes, or platform's",
                    StructuralRules::otherModulesJooq,
                ),
                Rule(
                    "the domain imports nothing from application or adapter",
                    StructuralRules::domainImportsApplicationOrAdapter,
                ),
                Rule(
                    "the core imports neither Spring web nor jOOQ",
                    StructuralRules::coreImportsSpringWebOrJooq,
                ),
                Rule("ids and single values are value classes", StructuralRules::notValueClasses),
                Rule("dependencies come through the constructor", StructuralRules::fieldInjection),
                Rule("time comes from the injected clock", StructuralRules::systemClockReads),
                Rule("an id prints its kind and its UUID", StructuralRules::idsWithoutKind),
                Rule(
                    "signatures use read-only collections",
                    StructuralRules::mutableCollectionsInSignatures,
                ),
                Rule(
                    "every endpoint names the command or query it sends",
                    StructuralRules::endpointsNotNamingWhatTheySend,
                ),
                Rule(
                    "a transaction has exactly one @InAccount parameter, unless @OutsideAccount or @EveryAccount",
                    StructuralRules::transactionsWithoutOneAccount,
                ),
                Rule(
                    "an @EveryAccount transaction is read-only, with no @InAccount or @OutsideAccount",
                    StructuralRules::everyAccountTransactionsThatCouldWriteOrNameAnAccount,
                ),
                Rule(
                    "transactions are opened by @Transactional, never TransactionTemplate",
                    StructuralRules::transactionTemplatesOutsidePlatform,
                ),
                Rule(
                    "only platform imports the Postgres driver",
                    StructuralRules::driverImportsOutsidePlatform,
                ),
                Rule(
                    "a repository method takes the account, but in account and identity",
                    StructuralRules::repositoryMethodsWithoutAnAccount,
                ),
                Rule(
                    "no type is named by its qualified name",
                    StructuralRules::qualifiedNames,
                ),
                Rule(
                    "platform imports nothing from a module, only platform and shared",
                    StructuralRules::platformImportsAModule,
                ),
            )

        @JvmStatic
        fun testRules(): List<Rule> =
            listOf(
                Rule(
                    "a test that moves TestClock or touches the JVM's logs or Sentry runs alone, @Isolated",
                    StructuralRules::sharedStateWithoutIsolated,
                ),
                Rule(
                    "a test that starts a Spring context, a container or WireMock is an @IntegrationTest",
                    StructuralRules::integrationTestsNotMarked,
                ),
                Rule(
                    "no type is named by its qualified name",
                    StructuralRules::qualifiedNames,
                ),
                Rule(
                    "platform imports nothing from a module, only platform and shared",
                    StructuralRules::platformImportsAModule,
                ),
            )
    }
}
