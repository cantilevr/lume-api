package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class Suggest(
    private val reader: WineReader,
) : QueryUseCase<Suggest.Query, List<String>> {
    override val permission = CellarPermissions.WINES_LIST

    override fun execute(input: Query): List<String> {
        val prefix = input.prefix.trim()
        if (prefix.isEmpty() || prefix.length > PREFIX_MAX) return emptyList()
        return reader.suggest(input.account, input.field, prefix)
    }

    data class Query(
        override val account: AccountId,
        val field: SuggestionField,
        val prefix: String,
    ) : PlatformQuery<List<String>>,
        ForAccount

    companion object {
        const val PREFIX_MAX = Producer.MAX
    }
}
