package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.persistence.ChangeHistory
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class ConnectionStore(
    private val connections: ConnectionRepository,
    private val tokens: OAuthTokenRepository,
    private val history: ChangeHistory,
    private val clock: Clock,
) {
    @Transactional
    fun end(
        @InAccount account: AccountId,
        id: ConnectionId,
        reason: ConnectionEndReason,
    ): Boolean {
        val connection = connections.lock(account, id)
        if (connection == null || connection.isEnded) return false
        connection.end(reason, clock.instant())
        check(connections.update(connection)) { "$id changed while it was being ended" }
        tokens.deleteOf(listOf(id))
        return true
    }

    @Transactional
    fun deleteInactive(
        @InAccount account: AccountId,
    ): Int {
        val deleted = connections.deleteInactive(account, clock.instant())
        tokens.deleteOf(deleted)
        history.erase(account, ConnectionRepository.TABLE, deleted.map { it.value })
        return deleted.size
    }
}
