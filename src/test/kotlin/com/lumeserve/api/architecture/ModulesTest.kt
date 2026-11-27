package com.lumeserve.api.architecture

import com.lumeserve.api.Application
import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules

class ModulesTest {
    @Test
    fun `modules use each other only through their Api and events, with no cycles`() {
        ApplicationModules.of(Application::class.java).verify()
    }
}
