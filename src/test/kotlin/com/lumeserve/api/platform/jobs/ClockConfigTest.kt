package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.ZoneOffset

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class)
class ClockConfigTest(
    private val clock: Clock,
) {
    @Test
    fun `the context's clock is in UTC and ticks in whole microseconds`() {
        // when
        val moments = List(100) { clock.instant() }

        // then
        clock.zone shouldBe ZoneOffset.UTC
        moments.forEach { it.nano % 1_000 shouldBe 0 }
    }
}
