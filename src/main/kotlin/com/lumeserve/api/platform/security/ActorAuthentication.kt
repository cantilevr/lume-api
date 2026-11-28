package com.lumeserve.api.platform.security

import org.springframework.security.authentication.AbstractAuthenticationToken

class ActorAuthentication(
    val actor: Actor,
) : AbstractAuthenticationToken(emptyList()) {
    init {
        isAuthenticated = true
    }

    override fun getPrincipal(): Actor = actor

    override fun getCredentials(): Any? = null
}
