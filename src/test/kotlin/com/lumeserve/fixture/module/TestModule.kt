package com.lumeserve.fixture.module

import com.lumeserve.api.platform.persistence.Migrations
import com.lumeserve.api.platform.persistence.Schema
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(Widgets::class, NestedWidgets::class)
class TestModule {
    @Bean
    fun testModuleSchema(migrations: Migrations): Schema =
        Schema("test_module", "com/lumeserve/fixture/module/migration").also(migrations::migrate)
}
