package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.OauthAuthorizationRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_AUTHORIZATION
import com.lumeserve.api.identity.internal.core.application.port.AuthorizationRepository
import com.lumeserve.api.identity.internal.core.domain.Approval
import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.AuthorizationRequest
import com.lumeserve.api.identity.internal.core.domain.ClientDocument
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.platform.security.ConnectionId
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class JooqAuthorizationRepository(
    private val db: DSLContext,
) : AuthorizationRepository {
    override fun find(id: AuthorizationId): Authorization? =
        select(byId(id)).fetchOne(::authorizationOf)

    override fun lock(id: AuthorizationId): Authorization? =
        select(byId(id)).forUpdate().fetchOne(::authorizationOf)

    override fun findByCodeHash(hash: TokenHash): Authorization? =
        select(byCodeHash(hash)).fetchOne(::authorizationOf)

    override fun lockByCodeHash(hash: TokenHash): Authorization? =
        select(byCodeHash(hash)).forUpdate().fetchOne(::authorizationOf)

    override fun insert(authorization: Authorization) {
        val request = authorization.request
        val approval = authorization.approval
        db
            .insertInto(OAUTH_AUTHORIZATION)
            .set(OAUTH_AUTHORIZATION.ID, authorization.id.value)
            .set(OAUTH_AUTHORIZATION.CLIENT_ID, request.clientId.value)
            .set(OAUTH_AUTHORIZATION.CLIENT_NAME, request.clientName.value)
            .set(
                OAUTH_AUTHORIZATION.DOCUMENT_REDIRECT_URIS,
                request.document
                    ?.redirectUris
                    ?.map(RedirectUri::value)
                    ?.toTypedArray(),
            ).set(OAUTH_AUTHORIZATION.DOCUMENT_FETCHED_AT, request.document?.fetchedAt)
            .set(OAUTH_AUTHORIZATION.REDIRECT_URI, request.redirectUri.value)
            .set(OAUTH_AUTHORIZATION.CODE_CHALLENGE, request.codeChallenge.value)
            .set(OAUTH_AUTHORIZATION.STATE, request.state)
            .set(OAUTH_AUTHORIZATION.CREATED_AT, authorization.createdAt)
            .set(OAUTH_AUTHORIZATION.EXPIRES_AT, authorization.expiresAt)
            .set(OAUTH_AUTHORIZATION.CONNECTION_ID, approval?.connection?.value)
            .set(OAUTH_AUTHORIZATION.CODE_HASH, approval?.codeHash?.value)
            .set(OAUTH_AUTHORIZATION.CODE_EXPIRES_AT, approval?.codeExpiresAt)
            .set(OAUTH_AUTHORIZATION.USED_AT, authorization.usedAt)
            .set(OAUTH_AUTHORIZATION.DENIED_AT, authorization.deniedAt)
            .set(OAUTH_AUTHORIZATION.VERSION, authorization.version)
            .execute()
    }

    override fun update(authorization: Authorization): Boolean {
        val approval = authorization.approval
        return db
            .update(OAUTH_AUTHORIZATION)
            .set(OAUTH_AUTHORIZATION.CONNECTION_ID, approval?.connection?.value)
            .set(OAUTH_AUTHORIZATION.CODE_HASH, approval?.codeHash?.value)
            .set(OAUTH_AUTHORIZATION.CODE_EXPIRES_AT, approval?.codeExpiresAt)
            .set(OAUTH_AUTHORIZATION.USED_AT, authorization.usedAt)
            .set(OAUTH_AUTHORIZATION.DENIED_AT, authorization.deniedAt)
            .set(OAUTH_AUTHORIZATION.VERSION, authorization.version + 1)
            .where(OAUTH_AUTHORIZATION.ID.eq(authorization.id.value))
            .and(OAUTH_AUTHORIZATION.VERSION.eq(authorization.version))
            .execute() == 1
    }

    override fun deleteDead(now: Instant): Int {
        val dead = now - Authorization.KEPT_DEAD
        val answered =
            DSL.least(
                OAUTH_AUTHORIZATION.USED_AT,
                OAUTH_AUTHORIZATION.DENIED_AT,
                OAUTH_AUTHORIZATION.CODE_EXPIRES_AT,
            )
        // The index's expression, never later than deadSince: it narrows, and changes nothing.
        val indexed =
            DSL.least(
                OAUTH_AUTHORIZATION.USED_AT,
                OAUTH_AUTHORIZATION.DENIED_AT,
                OAUTH_AUTHORIZATION.CODE_EXPIRES_AT,
                OAUTH_AUTHORIZATION.EXPIRES_AT,
            )
        return db
            .deleteFrom(OAUTH_AUTHORIZATION)
            .where(indexed.le(dead))
            .and(DSL.coalesce(answered, OAUTH_AUTHORIZATION.EXPIRES_AT).le(dead))
            .execute()
    }

    private fun select(condition: Condition) = db.selectFrom(OAUTH_AUTHORIZATION).where(condition)

    private fun byId(id: AuthorizationId) = OAUTH_AUTHORIZATION.ID.eq(id.value)

    private fun byCodeHash(hash: TokenHash) = OAUTH_AUTHORIZATION.CODE_HASH.eq(hash.value)

    private fun authorizationOf(row: OauthAuthorizationRecord) =
        Authorization(
            AuthorizationId(row.id),
            AuthorizationRequest(
                ClientIdentifier.parse(row.clientId),
                ClientName.of(row.clientName),
                row.documentRedirectUris?.let { uris ->
                    ClientDocument(
                        uris.map { RedirectUri.of(it) },
                        checkNotNull(row.documentFetchedAt),
                    )
                },
                RedirectUri.of(row.redirectUri),
                CodeChallenge.of(row.codeChallenge),
                row.state,
            ),
            row.createdAt,
            row.expiresAt,
            row.connectionId?.let { connection ->
                Approval(
                    ConnectionId(connection),
                    TokenHash(checkNotNull(row.codeHash)),
                    checkNotNull(row.codeExpiresAt),
                )
            },
            row.usedAt,
            row.deniedAt,
            row.version,
        )
}
