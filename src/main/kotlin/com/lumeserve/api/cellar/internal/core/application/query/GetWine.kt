package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class GetWine(
    private val reader: WineReader,
    private val intake: FileIntake,
) : QueryUseCase<GetWine.Query, WineView> {
    override val permission = CellarPermissions.WINES_VIEW

    override fun execute(input: Query): WineView {
        val record = reader.get(input.account, input.wine)
        return WineView.from(
            record,
            sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
        )
    }

    data class Query(
        override val account: AccountId,
        val wine: ListingId,
    ) : PlatformQuery<WineView>,
        ForAccount
}
