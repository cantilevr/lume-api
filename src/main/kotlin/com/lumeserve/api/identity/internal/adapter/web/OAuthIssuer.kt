package com.lumeserve.api.identity.internal.adapter.web

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI
import java.net.URISyntaxException

@ConfigurationProperties("lume.oauth")
class OAuthIssuer(
    issuer: String?,
    connectUrl: String?,
) {
    val issuer: String = checked(issuer, "issuer", "https://api.lumeserve.com")
    val connectUrl: String =
        checked(connectUrl, "connect-url", "https://console.lumeserve.com/connect")
    val resource: String = "${this.issuer}/mcp"

    private companion object {
        val LOOPBACK_HOSTS = setOf("127.0.0.1", "[::1]", "localhost")

        fun checked(
            setting: String?,
            name: String,
            example: String,
        ): String {
            require(setting != null && isAllowed(uriOf(setting))) {
                "lume.oauth.$name must be an absolute https URL with no query or fragment, " +
                    "or http on a loopback host, such as $example"
            }
            return setting
        }

        fun isAllowed(uri: URI?): Boolean {
            if (uri == null || uri.host.isNullOrEmpty()) return false
            if (uri.rawQuery != null || uri.rawFragment != null) return false
            return uri.scheme == "https" || (uri.scheme == "http" && uri.host in LOOPBACK_HOSTS)
        }

        fun uriOf(value: String): URI? =
            try {
                URI(value)
            } catch (_: URISyntaxException) {
                null
            }
    }
}
