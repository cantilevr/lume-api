package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class OAuthClient(
    val id: OAuthClientId,
    val clientId: ClientIdentifier,
    val kind: OAuthClientKind,
    val name: ClientName,
    val redirectUris: List<RedirectUri>,
    val fetchedAt: Instant?,
    val createdAt: Instant,
    val lastUsedAt: Instant,
    val version: Long,
) {
    companion object {
        const val MAX_REDIRECT_URIS = 10

        fun checkRedirectCount(count: Int) {
            if (count !in 1..MAX_REDIRECT_URIS) {
                throw InvalidValue(
                    IdentityErrors.OAUTH_REDIRECTS_TOO_MANY,
                    mapOf("max" to MAX_REDIRECT_URIS),
                )
            }
        }

        fun register(
            name: ClientName,
            redirectUris: List<RedirectUri>,
            now: Instant,
        ) = new(
            ClientIdentifier.registered(now),
            OAuthClientKind.REGISTERED,
            name,
            redirectUris,
            now,
        )

        fun fromDocument(
            clientId: ClientIdentifier,
            name: ClientName,
            redirectUris: List<RedirectUri>,
            now: Instant,
        ) = new(clientId, OAuthClientKind.METADATA_DOCUMENT, name, redirectUris, now)

        private fun new(
            clientId: ClientIdentifier,
            kind: OAuthClientKind,
            name: ClientName,
            redirectUris: List<RedirectUri>,
            now: Instant,
        ): OAuthClient {
            checkRedirectCount(redirectUris.size)
            return OAuthClient(
                OAuthClientId(UuidV7.next(Clock.fixed(now, ZoneOffset.UTC))),
                clientId,
                kind,
                name,
                redirectUris,
                fetchedAt = now.takeIf { kind == OAuthClientKind.METADATA_DOCUMENT },
                createdAt = now,
                lastUsedAt = now,
                version = 0,
            )
        }
    }
}
