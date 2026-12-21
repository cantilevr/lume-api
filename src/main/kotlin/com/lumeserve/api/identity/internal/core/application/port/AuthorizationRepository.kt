package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import java.time.Instant

interface AuthorizationRepository {
    fun find(id: AuthorizationId): Authorization?

    fun lock(id: AuthorizationId): Authorization?

    fun findByCodeHash(hash: TokenHash): Authorization?

    fun lockByCodeHash(hash: TokenHash): Authorization?

    fun insert(authorization: Authorization)

    fun update(authorization: Authorization): Boolean

    fun deleteDead(now: Instant): Int
}
