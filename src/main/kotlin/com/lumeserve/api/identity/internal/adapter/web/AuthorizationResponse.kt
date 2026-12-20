package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.view.AuthorizationView
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

data class AuthorizationResponse(
    val id: String,
    val clientName: String,
    val clientId: String,
    @field:Schema(allowableValues = [METADATA_DOCUMENT, REGISTERED])
    val clientKind: String,
    val redirectHost: String,
    val expiresAt: Instant,
) {
    companion object {
        private const val METADATA_DOCUMENT = "metadata-document"
        private const val REGISTERED = "registered"

        fun of(view: AuthorizationView) =
            AuthorizationResponse(
                view.id.value.toString(),
                view.clientName.value,
                view.clientId,
                when (view.clientKind) {
                    OAuthClientKind.METADATA_DOCUMENT -> METADATA_DOCUMENT
                    OAuthClientKind.REGISTERED -> REGISTERED
                },
                view.redirectHost,
                view.expiresAt,
            )
    }
}
