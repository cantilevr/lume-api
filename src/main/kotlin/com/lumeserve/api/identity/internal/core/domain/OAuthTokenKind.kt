package com.lumeserve.api.identity.internal.core.domain

import java.time.Duration

enum class OAuthTokenKind(
    val lifetime: Duration,
    val prefix: String,
) {
    ACCESS(Duration.ofHours(1), "lume_at_"),
    REFRESH(Duration.ofDays(REFRESH_DAYS), "lume_rt_"),
}

private const val REFRESH_DAYS = 30L
