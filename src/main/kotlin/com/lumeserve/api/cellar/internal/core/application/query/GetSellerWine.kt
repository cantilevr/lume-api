package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.SellerReader
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.application.view.InLanguage
import com.lumeserve.api.cellar.internal.core.application.view.PublicWineView
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class GetSellerWine(
    private val sellers: SellerReader,
    private val wines: WineReader,
    private val intake: FileIntake,
) : QueryUseCase<GetSellerWine.Query, InLanguage<PublicWineView>> {
    override val permission = CellarPermissions.CATALOGUE_VIEW

    override fun execute(input: Query): InLanguage<PublicWineView> {
        val seller = sellers.resolve(input.address) ?: throw NotFound(CellarErrors.SELLER_NOT_FOUND)
        val language = seller.languageFor(input.accepted)
        val record = wines.published(seller.account, input.wine)
        val view =
            PublicWineView.from(
                record,
                language,
                seller.details.languages,
                sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
            )
        return InLanguage(language, view)
    }

    /** The address as typed in the link; [accepted], the languages `Accept-Language` accepts, in its order. */
    data class Query(
        val address: String,
        val wine: ListingId,
        val accepted: List<Language>,
    ) : PlatformQuery<InLanguage<PublicWineView>>
}
