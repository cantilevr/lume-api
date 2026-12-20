package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.application.port.OAuthClientRepository
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.OAuthClientId
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional

@TestComponent
class ClientRows(
    private val clients: OAuthClientRepository,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun find(id: OAuthClientId): OAuthClient? = clients.find(id)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun findByClientId(clientId: ClientIdentifier): OAuthClient? = clients.findByClientId(clientId)

    @Transactional
    @OutsideAccount
    fun lockByClientId(clientId: ClientIdentifier): OAuthClient? = clients.lockByClientId(clientId)

    @Transactional
    @OutsideAccount
    fun upsertDocument(client: OAuthClient): OAuthClient = clients.upsertDocument(client)

    @Transactional
    @OutsideAccount
    fun update(client: OAuthClient): Boolean = clients.update(client)
}
