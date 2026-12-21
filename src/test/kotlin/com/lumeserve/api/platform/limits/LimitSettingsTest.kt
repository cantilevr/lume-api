package com.lumeserve.api.platform.limits

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LimitSettingsTest {
    @Test
    fun `unset, the limits are 600, 300, 120 a minute, 100 and 60 an hour`() {
        // given
        val settings = LimitSettings()

        // when
        val people = settings.limitOf(LimitRule.PEOPLE)
        val agents = settings.limitOf(LimitRule.AGENTS)
        val anonymous = settings.limitOf(LimitRule.ANONYMOUS)
        val registrations = settings.limitOf(LimitRule.CLIENT_REGISTRATIONS)
        val refreshes = settings.limitOf(LimitRule.AGENT_REFRESHES)

        // then
        people shouldBe 600
        agents shouldBe 300
        anonymous shouldBe 120
        registrations shouldBe 100
        refreshes shouldBe 60
    }

    @Test
    fun `a limit under 1 stops the API from starting`() {
        // when
        val people = runCatching { LimitSettings(peoplePerMinute = 0) }
        val agents = runCatching { LimitSettings(agentsPerMinute = 0) }
        val anonymous = runCatching { LimitSettings(anonymousPerMinute = -1) }
        val registrations = runCatching { LimitSettings(clientRegistrationsPerHour = 0) }
        val refreshes = runCatching { LimitSettings(agentRefreshesPerHour = 0) }

        // then
        people.exceptionOrNull()?.message shouldBe
            "lume.limits.people-per-minute must be at least 1"
        agents.exceptionOrNull()?.message shouldBe
            "lume.limits.agents-per-minute must be at least 1"
        anonymous.exceptionOrNull()?.message shouldBe
            "lume.limits.anonymous-per-minute must be at least 1"
        registrations.exceptionOrNull()?.message shouldBe
            "lume.limits.client-registrations-per-hour must be at least 1"
        refreshes.exceptionOrNull()?.message shouldBe
            "lume.limits.agent-refreshes-per-hour must be at least 1"
    }
}
