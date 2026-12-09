package com.lumeserve.api.identity.internal.adapter.security

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("lume.web")
class AllowedOrigin(
    allowedOrigin: String?,
) {
    val value: String

    init {
        require(allowedOrigin != null && ORIGIN.matches(allowedOrigin)) {
            "lume.web.allowed-origin must be Console's one origin, such as https://console.lumeserve.com"
        }
        value = allowedOrigin
    }

    private companion object {
        val ORIGIN = Regex("""https?://[a-z0-9]([a-z0-9.-]*[a-z0-9])?(:[0-9]{1,5})?""")
    }
}
