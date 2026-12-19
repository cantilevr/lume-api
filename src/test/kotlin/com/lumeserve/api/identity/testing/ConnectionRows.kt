package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.shared.AccountId
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional

@TestComponent
class ConnectionRows(
    private val connections: ConnectionRepository,
    private val command: InCommand,
) {
    @Transactional(readOnly = true)
    fun find(
        @InAccount account: AccountId,
        id: ConnectionId,
    ): Connection? = connections.find(account, id)

    @Transactional
    fun lock(
        @InAccount account: AccountId,
        id: ConnectionId,
    ): Connection? = connections.lock(account, id)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun findAcrossAccounts(id: ConnectionId): Connection? = connections.findAcrossAccounts(id)

    fun insert(connection: Connection) =
        command.inAccount(connection.account) { connections.insert(connection) }

    fun update(connection: Connection): Boolean =
        command.inAccount(connection.account) { connections.update(connection) }
}
