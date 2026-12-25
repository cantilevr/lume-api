package com.lumeserve.api.platform.testing

import org.junit.jupiter.api.Tag
import java.lang.annotation.Inherited

/** A test that starts a Spring context, a container or WireMock: `integrationTest` runs it. */
@Tag("integration")
@Inherited
@Target(AnnotationTarget.CLASS)
annotation class IntegrationTest
