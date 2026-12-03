package com.lumeserve.api.identity.internal.adapter.security

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("lume.web")
class AllowedOrigin(
    allowedOrigin: String?,
) {
    val value: String

    init {
        require(!allowedOrigin.isNullOrBlank()) {
            "lume.web.allowed-origin must be Console's origin, such as https://app.lumeserve.com"
        }
        value = allowedOrigin
    }
}
