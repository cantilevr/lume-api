package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class RemoveWine(
    private val store: WineStore,
) : CommandUseCase<RemoveWine.Command, Unit> {
    override val permission = CellarPermissions.WINES_REMOVE

    override fun execute(input: Command) = store.remove(input.account, input.wine, input.version)

    data class Command(
        override val account: AccountId,
        val wine: ListingId,
        val version: Long,
    ) : PlatformCommand<Unit>,
        ForAccount
}
