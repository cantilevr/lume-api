package com.lumeserve.api.platform.jobs

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import java.time.Clock

@SpringBootTest
class ClockConfigTest(
    private val clock: Clock,
) {
    @Test
    fun `the context injects the system clock in UTC`() {
        clock shouldBe Clock.systemUTC()
    }
}
