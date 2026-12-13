package com.lumeserve.api.identity.internal.core.application.query

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.PersonReader
import com.lumeserve.api.identity.internal.core.application.view.MeView
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class GetMe(
    private val reader: PersonReader,
) : QueryUseCase<GetMe.Query, MeView> {
    override val permission = IdentityPermissions.ME_VIEW

    override fun execute(input: Query) = MeView.from(reader.get(input.person))

    data class Query(
        val person: PersonId,
    ) : PlatformQuery<MeView>
}
