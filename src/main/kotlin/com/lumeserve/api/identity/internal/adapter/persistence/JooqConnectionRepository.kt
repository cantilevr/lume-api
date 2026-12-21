package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.ConnectionRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.CONNECTION
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_CLIENT
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_TOKEN
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.PERSON
import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.application.port.ConnectionRow
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.PersonName
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL.coalesce
import org.jooq.impl.DSL.exists
import org.jooq.impl.DSL.field
import org.jooq.impl.DSL.max
import org.jooq.impl.DSL.notExists
import org.jooq.impl.DSL.select
import org.jooq.impl.DSL.selectOne
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class JooqConnectionRepository(
    private val db: DSLContext,
) : ConnectionRepository {
    override fun find(
        account: AccountId,
        id: ConnectionId,
    ): Connection? = select(inAccount(account, id)).fetchOne(::connectionOf)

    override fun lock(
        account: AccountId,
        id: ConnectionId,
    ): Connection? = select(inAccount(account, id)).forUpdate().fetchOne(::connectionOf)

    override fun findAcrossAccounts(id: ConnectionId): Connection? =
        select(CONNECTION.ID.eq(id.value)).fetchOne(::connectionOf)

    override fun listActive(
        account: AccountId,
        now: Instant,
    ): List<ConnectionRow> {
        val liveRefresh =
            OAUTH_TOKEN.CONNECTION_ID
                .eq(CONNECTION.ID)
                .and(OAUTH_TOKEN.KIND.eq(JooqOAuthTokenRepository.REFRESH))
                .and(OAUTH_TOKEN.ROTATED_AT.isNull)
                .and(OAUTH_TOKEN.EXPIRES_AT.gt(now))
        val lastUse =
            field(
                select(
                    max(
                        coalesce(
                            OAUTH_TOKEN.LAST_USED_AT,
                            OAUTH_TOKEN.ROTATED_AT,
                            OAUTH_TOKEN.CREATED_AT,
                        ),
                    ),
                ).from(OAUTH_TOKEN)
                    .where(OAUTH_TOKEN.CONNECTION_ID.eq(CONNECTION.ID)),
            )
        return db
            .select(CONNECTION, OAUTH_CLIENT.NAME, PERSON.NAME, lastUse)
            .from(CONNECTION)
            .join(OAUTH_CLIENT)
            .on(OAUTH_CLIENT.ID.eq(CONNECTION.CLIENT_ID))
            .join(PERSON)
            .on(PERSON.ID.eq(CONNECTION.PERSON_ID))
            .where(CONNECTION.ACCOUNT_ID.eq(account.value))
            .and(CONNECTION.ENDED_AT.isNull)
            .and(exists(selectOne().from(OAUTH_TOKEN).where(liveRefresh)))
            .orderBy(CONNECTION.CREATED_AT.desc(), CONNECTION.ID.desc())
            .fetch { row ->
                val connection = connectionOf(row.value1())
                ConnectionRow(
                    connection,
                    ClientName.of(row.value2()),
                    connection.redirectUri.host,
                    PersonName.of(row.value3()),
                    checkNotNull(row.value4()),
                )
            }
    }

    override fun insert(connection: Connection) {
        db
            .insertInto(CONNECTION)
            .set(CONNECTION.ACCOUNT_ID, connection.account.value)
            .set(CONNECTION.ID, connection.id.value)
            .set(CONNECTION.PERSON_ID, connection.person.value)
            .set(CONNECTION.CLIENT_ID, connection.client.value)
            .set(CONNECTION.REDIRECT_URI, connection.redirectUri.value)
            .set(CONNECTION.CREATED_AT, connection.createdAt)
            .set(CONNECTION.ENDED_AT, connection.endedAt)
            .set(CONNECTION.END_REASON, connection.endReason?.let(::keyOf))
            .set(CONNECTION.VERSION, connection.version)
            .execute()
    }

    override fun update(connection: Connection): Boolean =
        db
            .update(CONNECTION)
            .set(CONNECTION.ENDED_AT, connection.endedAt)
            .set(CONNECTION.END_REASON, connection.endReason?.let(::keyOf))
            .set(CONNECTION.VERSION, connection.version + 1)
            .where(inAccount(connection.account, connection.id))
            .and(CONNECTION.VERSION.eq(connection.version))
            .execute() == 1

    override fun deleteInactive(
        account: AccountId,
        now: Instant,
    ): List<ConnectionId> {
        val cutoff = now - Connection.KEPT_INACTIVE
        val refresh =
            OAUTH_TOKEN.CONNECTION_ID
                .eq(CONNECTION.ID)
                .and(OAUTH_TOKEN.KIND.eq(JooqOAuthTokenRepository.REFRESH))
        val latestExpired =
            refresh.and(OAUTH_TOKEN.ROTATED_AT.isNull).and(OAUTH_TOKEN.EXPIRES_AT.le(cutoff))
        val neverExchanged =
            notExists(db.selectOne().from(OAUTH_TOKEN).where(refresh))
                .and(CONNECTION.CREATED_AT.le(cutoff))
        val inactive =
            CONNECTION.ENDED_AT
                .le(cutoff)
                .or(
                    CONNECTION.ENDED_AT.isNull.and(
                        exists(db.selectOne().from(OAUTH_TOKEN).where(latestExpired))
                            .or(neverExchanged),
                    ),
                )
        return db
            .deleteFrom(CONNECTION)
            .where(CONNECTION.ACCOUNT_ID.eq(account.value))
            .and(inactive)
            .returningResult(CONNECTION.ID)
            .fetch { (id) -> ConnectionId(checkNotNull(id)) }
    }

    private fun select(condition: Condition) = db.selectFrom(CONNECTION).where(condition)

    private fun inAccount(
        account: AccountId,
        id: ConnectionId,
    ) = CONNECTION.ACCOUNT_ID.eq(account.value).and(CONNECTION.ID.eq(id.value))

    private fun connectionOf(row: ConnectionRecord) =
        Connection(
            ConnectionId(row.id),
            AccountId(row.accountId),
            PersonId(row.personId),
            OAuthClientId(row.clientId),
            RedirectUri.of(row.redirectUri),
            row.createdAt,
            row.endedAt,
            row.endReason?.let(::reasonOf),
            row.version,
        )

    private fun keyOf(reason: ConnectionEndReason): String =
        when (reason) {
            ConnectionEndReason.DISCONNECTED -> DISCONNECTED
            ConnectionEndReason.REVOKED -> REVOKED
            ConnectionEndReason.REFRESH_REUSED -> REFRESH_REUSED
            ConnectionEndReason.MEMBERSHIP_GONE -> MEMBERSHIP_GONE
        }

    private fun reasonOf(key: String): ConnectionEndReason =
        when (key) {
            DISCONNECTED -> ConnectionEndReason.DISCONNECTED
            REVOKED -> ConnectionEndReason.REVOKED
            REFRESH_REUSED -> ConnectionEndReason.REFRESH_REUSED
            MEMBERSHIP_GONE -> ConnectionEndReason.MEMBERSHIP_GONE
            else -> error("unknown end reason $key")
        }

    private companion object {
        const val DISCONNECTED = "disconnected"
        const val REVOKED = "revoked"
        const val REFRESH_REUSED = "refresh-reused"
        const val MEMBERSHIP_GONE = "membership-gone"
    }
}
