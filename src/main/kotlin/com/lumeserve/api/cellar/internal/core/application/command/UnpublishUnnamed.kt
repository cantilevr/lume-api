package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class UnpublishUnnamed(
    private val store: WineStore,
) : CommandUseCase<UnpublishUnnamed.Command, Int> {
    override val permission = CellarPermissions.WINES_UNPUBLISH_UNNAMED

    override fun execute(input: Command): Int = store.unpublishUnnamed(input.account, input.removed)

    data class Command(
        override val account: AccountId,
        val removed: List<Language>,
    ) : PlatformCommand<Int>,
        ForAccount
}
