package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class ListWines(
    private val reader: WineReader,
    private val intake: FileIntake,
) : QueryUseCase<ListWines.Query, Page<WineView>> {
    override val permission = CellarPermissions.WINES_LIST

    override fun execute(input: Query): Page<WineView> {
        val page = reader.page(input.account, input.page, input.wines)
        return Page(
            page.items.map { record ->
                WineView.from(
                    record,
                    sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
                )
            },
            page.next,
            page.total,
        )
    }

    data class Query(
        override val account: AccountId,
        val page: PageRequest,
        val wines: WineQuery,
    ) : PlatformQuery<Page<WineView>>,
        ForAccount
}
