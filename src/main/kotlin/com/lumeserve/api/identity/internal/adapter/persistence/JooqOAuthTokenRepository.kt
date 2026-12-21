package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.OauthTokenRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.CONNECTION
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_TOKEN
import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.platform.security.ConnectionId
import org.jooq.Condition
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class JooqOAuthTokenRepository(
    private val db: DSLContext,
) : OAuthTokenRepository {
    override fun findByHash(
        hash: TokenHash,
        kind: OAuthTokenKind,
    ): OAuthToken? =
        db
            .selectFrom(OAUTH_TOKEN)
            .where(OAUTH_TOKEN.TOKEN_HASH.eq(hash.value))
            .and(OAUTH_TOKEN.KIND.eq(keyOf(kind)))
            .fetchOne(::tokenOf)

    override fun lock(id: OAuthTokenId): OAuthToken? =
        db
            .selectFrom(OAUTH_TOKEN)
            .where(OAUTH_TOKEN.ID.eq(id.value))
            .forUpdate()
            .fetchOne(::tokenOf)

    override fun insert(token: OAuthToken) {
        db
            .insertInto(OAUTH_TOKEN)
            .set(OAUTH_TOKEN.ID, token.id.value)
            .set(OAUTH_TOKEN.CONNECTION_ID, token.connection.value)
            .set(OAUTH_TOKEN.KIND, keyOf(token.kind))
            .set(OAUTH_TOKEN.TOKEN_HASH, token.tokenHash.value)
            .set(OAUTH_TOKEN.CREATED_AT, token.createdAt)
            .set(OAUTH_TOKEN.EXPIRES_AT, token.expiresAt)
            .set(OAUTH_TOKEN.LAST_USED_AT, token.lastUsedAt)
            .set(OAUTH_TOKEN.ROTATED_AT, token.rotatedAt)
            .set(OAUTH_TOKEN.VERSION, token.version)
            .execute()
    }

    override fun update(token: OAuthToken): Boolean =
        db
            .update(OAUTH_TOKEN)
            .set(OAUTH_TOKEN.LAST_USED_AT, token.lastUsedAt)
            .set(OAUTH_TOKEN.ROTATED_AT, token.rotatedAt)
            .set(OAUTH_TOKEN.VERSION, token.version + 1)
            .where(OAUTH_TOKEN.ID.eq(token.id.value))
            .and(OAUTH_TOKEN.VERSION.eq(token.version))
            .execute() == 1

    override fun deleteOf(connections: Collection<ConnectionId>): Int =
        deleteLocked(OAUTH_TOKEN.CONNECTION_ID.`in`(connections.map { it.value }))

    override fun deleteExpired(now: Instant): Int {
        val rotated = OAUTH_TOKEN.KIND.eq(REFRESH).and(OAUTH_TOKEN.ROTATED_AT.isNotNull)
        return deleteLocked(
            OAUTH_TOKEN.KIND
                .eq(ACCESS)
                .or(rotated)
                .and(OAUTH_TOKEN.EXPIRES_AT.le(now - OAuthToken.KEPT_EXPIRED)),
        )
    }

    private fun deleteLocked(condition: Condition): Int {
        val locked =
            db
                .select(OAUTH_TOKEN.ID)
                .from(OAUTH_TOKEN)
                .where(condition)
                .orderBy(OAUTH_TOKEN.ID)
                .forUpdate()
        return db.deleteFrom(OAUTH_TOKEN).where(OAUTH_TOKEN.ID.`in`(locked)).execute()
    }

    override fun deleteOrphaned(): Int =
        db
            .deleteFrom(OAUTH_TOKEN)
            .whereNotExists(
                db.selectOne().from(CONNECTION).where(CONNECTION.ID.eq(OAUTH_TOKEN.CONNECTION_ID)),
            ).execute()

    private fun tokenOf(row: OauthTokenRecord) =
        OAuthToken(
            OAuthTokenId(row.id),
            ConnectionId(row.connectionId),
            kindOf(row.kind),
            TokenHash(row.tokenHash),
            row.createdAt,
            row.expiresAt,
            row.lastUsedAt,
            row.rotatedAt,
            row.version,
        )

    private fun keyOf(kind: OAuthTokenKind): String =
        when (kind) {
            OAuthTokenKind.ACCESS -> ACCESS
            OAuthTokenKind.REFRESH -> REFRESH
        }

    private fun kindOf(key: String): OAuthTokenKind =
        when (key) {
            ACCESS -> OAuthTokenKind.ACCESS
            REFRESH -> OAuthTokenKind.REFRESH
            else -> error("unknown token kind $key")
        }

    companion object {
        private const val ACCESS = "access"
        const val REFRESH = "refresh"
    }
}
