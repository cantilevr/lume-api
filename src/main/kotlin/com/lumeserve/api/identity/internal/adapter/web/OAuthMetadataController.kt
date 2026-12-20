package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@Hidden
@RestController
@EnableConfigurationProperties(OAuthIssuer::class)
class OAuthMetadataController(
    issuer: OAuthIssuer,
) {
    private val authorizationServer = AuthorizationServerMetadata.of(issuer)
    private val protectedResource = ProtectedResourceMetadata.of(issuer)

    @GetMapping("/.well-known/oauth-authorization-server")
    fun authorizationServer(): AuthorizationServerMetadata = authorizationServer

    @GetMapping(PROTECTED_RESOURCE)
    fun protectedResource(): ProtectedResourceMetadata = protectedResource

    companion object {
        const val PROTECTED_RESOURCE = "/.well-known/oauth-protected-resource/mcp"
    }
}
