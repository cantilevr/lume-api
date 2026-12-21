package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.application.view.ConnectionView
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class ConnectionReader(
    private val connections: ConnectionRepository,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    fun list(
        @InAccount account: AccountId,
    ): List<ConnectionView> =
        connections.listActive(account, clock.instant()).map(ConnectionView::from)
}
