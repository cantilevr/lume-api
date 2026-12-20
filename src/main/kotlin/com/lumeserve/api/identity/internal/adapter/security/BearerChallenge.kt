package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.adapter.web.OAuthMetadataController
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import org.springframework.stereotype.Component

@Component
class BearerChallenge(
    issuer: OAuthIssuer,
) {
    private val resourceMetadata =
        "resource_metadata=\"${issuer.issuer}${OAuthMetadataController.PROTECTED_RESOURCE}\""

    fun header(invalidToken: Boolean): String =
        if (invalidToken) {
            "Bearer error=\"invalid_token\", $resourceMetadata"
        } else {
            "Bearer $resourceMetadata"
        }
}
