package com.lumeserve.api.identity.internal.core.application.query

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.ConnectionReader
import com.lumeserve.api.identity.internal.core.application.view.ConnectionView
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class ListAgents(
    private val reader: ConnectionReader,
) : QueryUseCase<ListAgents.Query, List<ConnectionView>> {
    override val permission = IdentityPermissions.AGENTS_LIST

    override fun execute(input: Query) = reader.list(input.account)

    data class Query(
        override val account: AccountId,
    ) : PlatformQuery<List<ConnectionView>>,
        ForAccount
}
