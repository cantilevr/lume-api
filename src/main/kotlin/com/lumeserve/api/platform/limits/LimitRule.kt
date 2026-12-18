package com.lumeserve.api.platform.limits

import java.time.Duration

enum class LimitRule(
    val window: Duration,
) {
    PEOPLE(Duration.ofMinutes(1)),
    ANONYMOUS(Duration.ofMinutes(1)),
    ;

    val tag: String = name.lowercase().replace('_', '-')
}

data class LimitKey(
    val rule: LimitRule,
    val key: String,
)
