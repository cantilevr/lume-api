package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountAccess
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.application.view.AccountView
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class ChangeLanguages(
    private val store: AccountStore,
    private val logos: LogoFiles,
    private val access: AccountAccess,
) : CommandUseCase<ChangeLanguages.Command, AccountView> {
    override val permission = AccountPermissions.LANGUAGES_CHANGE

    override fun execute(input: Command): AccountView {
        val account = store.changeLanguages(input.account, input.version, input.languages)
        return AccountView.from(
            account,
            account.logo?.let { logos.publicUrl(it).toString() },
            access.permissionsOf(CurrentCall.get().actor, account),
        )
    }

    data class Command(
        override val account: AccountId,
        val version: Long,
        val languages: Languages,
    ) : PlatformCommand<AccountView>,
        ForAccount
}
