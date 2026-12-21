package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.OAuthClientRepository
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.InvalidValue
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class OAuthClientReader(
    private val clients: OAuthClientRepository,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun byClientId(clientId: ClientIdentifier): OAuthClient? = clients.findByClientId(clientId)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun byClientId(raw: String): OAuthClient? {
        val clientId =
            try {
                ClientIdentifier.parse(raw)
            } catch (_: InvalidValue) {
                return null
            }
        return clients.findByClientId(clientId)
    }
}
