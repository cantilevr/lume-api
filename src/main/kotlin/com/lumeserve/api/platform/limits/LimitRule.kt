package com.lumeserve.api.platform.limits

import java.time.Duration

enum class LimitRule(
    val window: Duration,
) {
    PEOPLE(Duration.ofMinutes(1)),
    AGENTS(Duration.ofMinutes(1)),
    ANONYMOUS(Duration.ofMinutes(1)),
    CLIENT_REGISTRATIONS(Duration.ofHours(1)),
    AGENT_REFRESHES(Duration.ofHours(1)),
    ;

    val tag: String = name.lowercase().replace('_', '-')

    companion object {
        const val REFUSED = "lume.limit.refused"
        const val RULE_TAG = "rule"
    }
}

data class LimitKey(
    val rule: LimitRule,
    val key: String,
)
