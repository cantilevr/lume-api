package com.lumeserve.api.architecture

import com.lumeserve.api.Application
import com.tngtech.archunit.core.importer.ImportOption
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules
import org.springframework.modulith.core.Violations

class ModulesTest {
    @Test
    fun `modules use each other only through their Api and events, with no cycles`() {
        ApplicationModules.of(Application::class.java).verify()
    }

    @Test
    fun `reaching into another module's internals fails`() {
        val violations =
            shouldThrow<Violations> { fixture("reach").verify() }

        violations.message shouldContain "fixture.modulith.reach.b.internal.Hidden"
    }

    @Test
    fun `a cycle between modules fails`() {
        val violations =
            shouldThrow<Violations> { fixture("cycle").verify() }

        violations.message shouldContain "Cycle detected"
    }

    @Test
    fun `using another module's Api passes`() {
        fixture("clean").verify()
    }

    private fun fixture(name: String): ApplicationModules =
        ApplicationModules.of("fixture.modulith.$name", ImportOption { true })
}
