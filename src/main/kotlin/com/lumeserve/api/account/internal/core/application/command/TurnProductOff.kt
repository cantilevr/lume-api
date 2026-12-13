package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class TurnProductOff(
    private val store: AccountStore,
) : CommandUseCase<TurnProductOff.Command, Unit> {
    override val permission = AccountPermissions.PRODUCTS_TURN_OFF

    override fun execute(input: Command) = store.turnOff(input.account, input.product)

    data class Command(
        override val account: AccountId,
        val product: Module,
    ) : PlatformCommand<Unit>,
        ForAccount
}
