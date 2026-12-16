package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.Konsist
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import org.junit.jupiter.api.Test

class RepositoryAccountRuleTest {
    @Test
    fun `fails on a port method with no account, but in account, identity, and cellar's one`() {
        // given
        val scope = Konsist.scopeFromDirectory("src/test/resources/architecture/repository-account")

        // when
        val found = StructuralRules.repositoryMethodsWithoutAnAccount(scope)

        // then
        found.map { it.substringAfter(": ") } shouldContainExactlyInAnyOrder
            listOf(
                "BottleRepository.page",
                "BottleRepository.count",
                "SellerRepository.all",
                "SellerRepository.withPublished",
            )
    }
}
