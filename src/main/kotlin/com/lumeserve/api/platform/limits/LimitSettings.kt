package com.lumeserve.api.platform.limits

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("lume.limits")
data class LimitSettings(
    val peoplePerMinute: Int = 600,
    val agentsPerMinute: Int = 300,
    val anonymousPerMinute: Int = 120,
    val clientRegistrationsPerHour: Int = 100,
    val agentRefreshesPerHour: Int = 60,
) {
    init {
        require(peoplePerMinute >= 1) { "lume.limits.people-per-minute must be at least 1" }
        require(agentsPerMinute >= 1) { "lume.limits.agents-per-minute must be at least 1" }
        require(anonymousPerMinute >= 1) { "lume.limits.anonymous-per-minute must be at least 1" }
        require(clientRegistrationsPerHour >= 1) {
            "lume.limits.client-registrations-per-hour must be at least 1"
        }
        require(agentRefreshesPerHour >= 1) {
            "lume.limits.agent-refreshes-per-hour must be at least 1"
        }
    }

    fun limitOf(rule: LimitRule): Int =
        when (rule) {
            LimitRule.PEOPLE -> peoplePerMinute
            LimitRule.AGENTS -> agentsPerMinute
            LimitRule.ANONYMOUS -> anonymousPerMinute
            LimitRule.CLIENT_REGISTRATIONS -> clientRegistrationsPerHour
            LimitRule.AGENT_REFRESHES -> agentRefreshesPerHour
        }
}
