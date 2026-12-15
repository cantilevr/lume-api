package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.service.SellerReader
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.application.view.InLanguage
import com.lumeserve.api.cellar.internal.core.application.view.PublicWineView
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.Language
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class ListSellerWines(
    private val sellers: SellerReader,
    private val wines: WineReader,
    private val intake: FileIntake,
) : QueryUseCase<ListSellerWines.Query, InLanguage<Page<PublicWineView>>> {
    override val permission = CellarPermissions.CATALOGUE_LIST

    override fun execute(input: Query): InLanguage<Page<PublicWineView>> {
        val seller = sellers.resolve(input.address) ?: throw NotFound(CellarErrors.SELLER_NOT_FOUND)
        val languages = seller.details.languages
        val language = input.accepted.firstOrNull { languages.has(it) } ?: languages.main
        val query =
            WineQuery(WineStatus.PUBLISHED, input.producer, input.region, input.grape)
        val page = wines.page(seller.account, input.page, query)
        val views =
            page.items.map { record ->
                PublicWineView.from(
                    record,
                    language,
                    sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
                )
            }
        return InLanguage(language, Page(views, page.next, total = null))
    }

    /** The address as typed in the link; [accepted], the languages `Accept-Language` accepts, in its order. */
    data class Query(
        val address: String,
        val page: PageRequest,
        val producer: String? = null,
        val region: String? = null,
        val grape: String? = null,
        val accepted: List<Language> = emptyList(),
    ) : PlatformQuery<InLanguage<Page<PublicWineView>>>
}
