package com.lumeserve.api.platform.command

import io.kotest.matchers.collections.shouldBeEmpty
import org.junit.jupiter.api.Test

class LockSpaceTest {
    @Test
    fun `no two lock spaces share a number`() {
        // when
        val shared = LockSpace.entries.groupBy { it.number }.filterValues { it.size > 1 }

        // then
        shared.keys.shouldBeEmpty()
    }
}
