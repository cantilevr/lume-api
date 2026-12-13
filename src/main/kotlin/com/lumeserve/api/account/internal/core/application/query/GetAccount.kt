package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountAccess
import com.lumeserve.api.account.internal.core.application.service.AccountReader
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.application.view.AccountView
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class GetAccount(
    private val reader: AccountReader,
    private val logos: LogoFiles,
    private val access: AccountAccess,
) : QueryUseCase<GetAccount.Query, AccountView> {
    override val permission = AccountPermissions.ACCOUNTS_VIEW

    override fun execute(input: Query): AccountView {
        val account = reader.get(input.account)
        return AccountView.from(
            account,
            account.logo?.let { logos.publicUrl(it).toString() },
            access.permissionsOf(CurrentCall.get().actor, account),
        )
    }

    data class Query(
        override val account: AccountId,
    ) : PlatformQuery<AccountView>,
        ForAccount
}
