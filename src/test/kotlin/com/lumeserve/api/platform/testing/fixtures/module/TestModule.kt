package com.lumeserve.api.platform.testing.fixtures.module

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(TestModuleMigration::class, FixtureCommand::class, Widgets::class, NestedWidgets::class)
class TestModule
