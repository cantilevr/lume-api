package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountAccess
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.application.view.AccountView
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class ChangeAccountDetails(
    private val store: AccountStore,
    private val logos: LogoFiles,
    private val access: AccountAccess,
) : CommandUseCase<ChangeAccountDetails.Command, AccountView> {
    override val permission = AccountPermissions.DETAILS_CHANGE

    override fun execute(input: Command): AccountView {
        val account = store.changeDetails(input.account, input.version, input.name, input.whatsapp)
        return AccountView.from(
            account,
            account.logo?.let { logos.publicUrl(it).toString() },
            access.permissionsOf(CurrentCall.get().actor, account),
        )
    }

    data class Command(
        override val account: AccountId,
        val version: Long,
        val name: Change<AccountName>,
        val whatsapp: Change<PhoneNumber?>,
    ) : PlatformCommand<AccountView>,
        ForAccount
}
