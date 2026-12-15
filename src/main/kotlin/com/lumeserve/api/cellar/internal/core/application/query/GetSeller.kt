package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.SellerReader
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.application.view.SellerView
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.error.NotFound
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class GetSeller(
    private val sellers: SellerReader,
    private val wines: WineReader,
) : QueryUseCase<GetSeller.Query, SellerView> {
    override val permission = CellarPermissions.SELLERS_VIEW

    override fun execute(input: Query): SellerView {
        val seller = sellers.resolve(input.address) ?: throw NotFound(CellarErrors.SELLER_NOT_FOUND)
        return SellerView.from(seller, wines.filters(seller.account))
    }

    /** The address as typed in the link: an invalid one finds no seller, never a 422. */
    data class Query(
        val address: String,
    ) : PlatformQuery<SellerView>
}
