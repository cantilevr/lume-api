package com.lumeserve.api.identity.internal.core.application.view

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import java.time.Instant

data class AuthorizationView(
    val id: AuthorizationId,
    val clientName: ClientName,
    val clientId: String,
    val clientKind: OAuthClientKind,
    val redirectHost: String,
    val expiresAt: Instant,
) {
    companion object {
        fun from(authorization: Authorization): AuthorizationView {
            val request = authorization.request
            return AuthorizationView(
                authorization.id,
                request.clientName,
                request.clientId.value,
                if (request.clientId.isDocument) {
                    OAuthClientKind.METADATA_DOCUMENT
                } else {
                    OAuthClientKind.REGISTERED
                },
                request.redirectUri.host,
                authorization.expiresAt,
            )
        }
    }
}
