package com.lumeserve.api.identity.internal.adapter.security

import org.springframework.boot.context.properties.ConfigurationProperties
import java.security.MessageDigest

@ConfigurationProperties("lume.admin")
class ApiKeyHash(
    apiKeyHash: String?,
) {
    private val value: ByteArray

    init {
        require(apiKeyHash != null && HEX.matches(apiKeyHash)) {
            "lume.admin.api-key-hash must be the admin key's SHA-256, as 64 lowercase hex characters"
        }
        value = apiKeyHash.hexToByteArray()
    }

    fun matches(key: String): Boolean =
        MessageDigest.isEqual(
            MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)),
            value,
        )

    override fun toString() = "ApiKeyHash(***)"

    private companion object {
        val HEX = Regex("[0-9a-f]{64}")
    }
}
