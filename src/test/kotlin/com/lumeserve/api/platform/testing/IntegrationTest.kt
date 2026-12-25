package com.lumeserve.api.platform.testing

import org.junit.jupiter.api.Tag

/** A test that starts a Spring context, a container or WireMock: `integrationTest` runs it. */
@Tag("integration")
@Target(AnnotationTarget.CLASS)
annotation class IntegrationTest
