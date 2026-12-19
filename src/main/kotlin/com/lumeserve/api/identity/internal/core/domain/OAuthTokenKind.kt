package com.lumeserve.api.identity.internal.core.domain

import java.time.Duration

enum class OAuthTokenKind(
    val lifetime: Duration,
    val prefix: String,
) {
    ACCESS(TokenLifetimes.ACCESS, "lume_at_"),
    REFRESH(TokenLifetimes.REFRESH, "lume_rt_"),
}

private object TokenLifetimes {
    val ACCESS: Duration = Duration.ofHours(1)
    val REFRESH: Duration = Duration.ofDays(30)
}
