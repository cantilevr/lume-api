package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component

@Component
class GetWine(
    private val reader: WineReader,
) : QueryUseCase<GetWine.Query, WineView> {
    override val permission = CellarPermissions.WINES_VIEW

    override fun execute(input: Query): WineView =
        WineView.from(reader.get(input.account, input.wine), sheetUrl = null)

    data class Query(
        override val account: AccountId,
        val wine: ListingId,
    ) : com.lumeserve.api.platform.command.Query<WineView>,
        ForAccount
}
