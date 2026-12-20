package com.lumeserve.api.identity.internal.core.application.service

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI
import java.net.URISyntaxException

@ConfigurationProperties("lume.oauth")
class OAuthIssuer(
    issuer: String?,
    connectUrl: String?,
) {
    val issuer: String = checkedIssuer(issuer)
    val connectUrl: String = checkedConnectUrl(connectUrl)
    val resource: String = "${this.issuer}/mcp"
    val resourceMetadata: String = "${this.issuer}$RESOURCE_METADATA_PATH"

    companion object {
        const val RESOURCE_METADATA_PATH = "/.well-known/oauth-protected-resource/mcp"

        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "[::1]", "localhost")

        private fun checkedIssuer(setting: String?): String {
            val uri = setting?.let(::uriOf)
            require(setting != null && isAllowed(uri) && uri?.rawPath.isNullOrEmpty()) {
                "lume.oauth.issuer must be an https origin with no path, query or fragment, " +
                    "or http on a loopback host, such as https://api.lumeserve.com"
            }
            return setting
        }

        private fun checkedConnectUrl(setting: String?): String {
            require(setting != null && isAllowed(uriOf(setting))) {
                "lume.oauth.connect-url must be an absolute https URL with no query or fragment, " +
                    "or http on a loopback host, such as https://console.lumeserve.com/connect"
            }
            return setting
        }

        private fun isAllowed(uri: URI?): Boolean {
            if (uri == null || uri.host.isNullOrEmpty()) return false
            if (uri.rawQuery != null || uri.rawFragment != null) return false
            return uri.scheme == "https" || (uri.scheme == "http" && uri.host in LOOPBACK_HOSTS)
        }

        private fun uriOf(value: String): URI? =
            try {
                URI(value)
            } catch (_: URISyntaxException) {
                null
            }
    }
}
