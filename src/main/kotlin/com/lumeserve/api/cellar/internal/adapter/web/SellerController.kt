package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.query.GetSeller
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController

@RestController
class SellerController(
    private val dispatcher: Dispatcher,
) {
    @GetMapping("/cellar/sellers/{address}", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(GetSeller.Query::class)
    @Refuses(CellarErrors.SELLER_NOT_FOUND)
    fun getSeller(
        @PathVariable address: String,
    ): SellerResponse = SellerResponse.of(dispatcher.ask(GetSeller.Query(address)))
}
