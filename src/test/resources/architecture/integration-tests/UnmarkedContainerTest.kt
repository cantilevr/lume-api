package com.lumeserve.api.shelf

import org.junit.jupiter.api.Tag
import org.testcontainers.containers.GenericContainer

@Tag("other")
class UnmarkedContainerTest {
    private val container = GenericContainer("axllent/mailpit")
}
