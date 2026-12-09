package com.lumeserve.api.cellar.testing

import com.lumeserve.api.platform.testing.fixtures.InCommand
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(WineBuilder::class, WineRows::class, InCommand::class)
class CellarFixtures
