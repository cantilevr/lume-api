package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

/**
 * The addresses of the accounts with Cellar on and a published wine, for lume-cellar's sitemap
 * index. A page can hold fewer than its limit, or none, and still have a next.
 */
@Component
class ListSellers(
    private val accounts: AccountApi,
    private val wines: WineReader,
) : QueryUseCase<ListSellers.Query, Page<String>> {
    override val permission = CellarPermissions.SELLERS_LIST

    override fun execute(input: Query): Page<String> {
        val page = accounts.addressesWith(Module.CELLAR, input.page)
        val selling = wines.withPublished(page.items.map { it.account }.toSet())
        return Page(
            page.items.filter { it.account in selling }.map { it.address },
            page.next,
            total = null,
        )
    }

    data class Query(
        val page: PageRequest,
    ) : PlatformQuery<Page<String>>
}
