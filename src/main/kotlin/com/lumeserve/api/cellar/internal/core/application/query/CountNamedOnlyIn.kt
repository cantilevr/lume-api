package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class CountNamedOnlyIn(
    private val reader: WineReader,
) : QueryUseCase<CountNamedOnlyIn.Query, Long> {
    override val permission = CellarPermissions.WINES_LIST

    override fun execute(input: Query): Long =
        reader.countNamedOnlyIn(input.account, input.language)

    data class Query(
        override val account: AccountId,
        val language: Language,
    ) : PlatformQuery<Long>,
        ForAccount
}
