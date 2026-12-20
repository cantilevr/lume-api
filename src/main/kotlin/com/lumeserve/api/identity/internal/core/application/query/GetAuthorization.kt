package com.lumeserve.api.identity.internal.core.application.query

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationReader
import com.lumeserve.api.identity.internal.core.application.view.AuthorizationView
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.platform.command.QueryUseCase
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class GetAuthorization(
    private val reader: AuthorizationReader,
) : QueryUseCase<GetAuthorization.Query, AuthorizationView> {
    override val permission = IdentityPermissions.AUTHORIZATIONS_VIEW

    override fun execute(input: Query) = reader.get(input.authorization)

    data class Query(
        val authorization: AuthorizationId,
    ) : PlatformQuery<AuthorizationView>
}
