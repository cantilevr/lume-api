package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock

@SpringBootTest
@Import(TestDatabase::class)
class ClockConfigTest(
    private val clock: Clock,
) {
    @Test
    fun `the context injects the system clock in UTC`() {
        clock shouldBe Clock.systemUTC()
    }
}
