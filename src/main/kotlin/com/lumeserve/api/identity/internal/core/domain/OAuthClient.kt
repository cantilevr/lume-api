package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class OAuthClient(
    val id: OAuthClientId,
    val clientId: ClientIdentifier,
    val kind: OAuthClientKind,
    name: ClientName,
    redirectUris: List<RedirectUri>,
    fetchedAt: Instant?,
    val createdAt: Instant,
    lastUsedAt: Instant,
    val version: Long,
) {
    var lastUsedAt = lastUsedAt
        private set
    var name = name
        private set
    var redirectUris = redirectUris
        private set
    var fetchedAt = fetchedAt
        private set

    fun isStale(now: Instant): Boolean = isOlderThan(STALE_AFTER, now)

    fun isServable(now: Instant): Boolean = !isOlderThan(SERVES_STALE, now)

    fun use(now: Instant) {
        lastUsedAt = now
    }

    fun accepts(redirectUri: RedirectUri): Boolean =
        redirectUris.any { it.matches(redirectUri.value) }

    fun refresh(
        name: ClientName,
        redirectUris: List<RedirectUri>,
        now: Instant,
    ) {
        check(kind == OAuthClientKind.METADATA_DOCUMENT) { "$id has no document to refresh" }
        checkRedirectCount(redirectUris.size)
        this.name = name
        this.redirectUris = redirectUris
        fetchedAt = now
    }

    private fun isOlderThan(
        age: Duration,
        now: Instant,
    ): Boolean {
        val fetched = checkNotNull(fetchedAt) { "$id was never fetched" }
        return !now.isBefore(fetched + age)
    }

    companion object {
        const val MAX_REDIRECT_URIS = 10
        val STALE_AFTER: Duration = Duration.ofDays(1)
        val SERVES_STALE: Duration = Duration.ofDays(30)
        val KEPT_UNUSED: Duration = Duration.ofDays(90)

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
