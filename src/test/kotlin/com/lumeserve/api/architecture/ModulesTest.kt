package com.lumeserve.api.architecture

import com.lumeserve.api.Application
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules

class ModulesTest {
    private val modules = ApplicationModules.of(Application::class.java)
    private val packages =
        modules.map { it.basePackage.name.substringAfterLast('.') }.toSet() -
            setOf("shared", "platform")

    @Test
    fun `modules use each other only through their Api and events, with no cycles`() {
        modules.verify()
    }

    @Test
    fun `every module has an entry in Module`() {
        packages.filter { pkg -> Module.entries.none { it.packageName() == pkg } }.shouldBeEmpty()
    }

    @Test
    fun `every base module's entry has a module`() {
        Module.entries
            .filterNot { it.isProduct }
            .filterNot { it.packageName() in packages }
            .shouldBeEmpty()
    }

    private fun Module.packageName(): String = key.replace("-", "")
}
