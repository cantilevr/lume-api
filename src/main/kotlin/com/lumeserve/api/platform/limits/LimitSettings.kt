package com.lumeserve.api.platform.limits

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("lume.limits")
data class LimitSettings(
    val peoplePerMinute: Int = 600,
    val anonymousPerMinute: Int = 120,
) {
    fun limitOf(rule: LimitRule): Int =
        when (rule) {
            LimitRule.PEOPLE -> peoplePerMinute
            LimitRule.ANONYMOUS -> anonymousPerMinute
        }
}
