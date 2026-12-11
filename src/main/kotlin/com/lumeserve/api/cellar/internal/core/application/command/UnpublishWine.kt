package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component

@Component
class UnpublishWine(
    private val store: WineStore,
) : CommandUseCase<UnpublishWine.Command, WineView> {
    override val permission = CellarPermissions.WINES_UNPUBLISH

    override fun execute(input: Command): WineView =
        WineView.from(store.unpublish(input.account, input.wine, input.version), sheetUrl = null)

    data class Command(
        override val account: AccountId,
        val wine: ListingId,
        val version: Long,
    ) : com.lumeserve.api.platform.command.Command<WineView>,
        ForAccount
}
