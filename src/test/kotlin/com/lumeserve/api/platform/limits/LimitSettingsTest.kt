package com.lumeserve.api.platform.limits

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LimitSettingsTest {
    @Test
    fun `unset, a person may make 600 requests a minute and an address 120`() {
        // given
        val settings = LimitSettings()

        // when
        val people = settings.limitOf(LimitRule.PEOPLE)
        val anonymous = settings.limitOf(LimitRule.ANONYMOUS)

        // then
        people shouldBe 600
        anonymous shouldBe 120
    }

    @Test
    fun `a limit under 1 stops the API from starting`() {
        // when
        val people = runCatching { LimitSettings(peoplePerMinute = 0) }
        val anonymous = runCatching { LimitSettings(anonymousPerMinute = -1) }

        // then
        people.exceptionOrNull()?.message shouldBe
            "lume.limits.people-per-minute must be at least 1"
        anonymous.exceptionOrNull()?.message shouldBe
            "lume.limits.anonymous-per-minute must be at least 1"
    }
}
