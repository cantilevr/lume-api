package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountAccess
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.account.internal.core.application.view.AccountView
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class RemoveLogo(
    private val store: AccountStore,
    private val access: AccountAccess,
) : CommandUseCase<RemoveLogo.Command, AccountView> {
    override val permission = AccountPermissions.LOGO_REMOVE

    override fun execute(input: Command): AccountView {
        val account = store.removeLogo(input.account, input.version)
        return AccountView.from(
            account,
            null,
            access.permissionsOf(CurrentCall.get().actor, account),
        )
    }

    data class Command(
        override val account: AccountId,
        val version: Long,
    ) : PlatformCommand<AccountView>,
        ForAccount
}
