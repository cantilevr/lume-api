package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.CONNECTION
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MAGIC_LINK
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_AUTHORIZATION
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_CLIENT
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_TOKEN
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.SESSION
import com.lumeserve.api.identity.internal.core.application.port.AuthorizationRepository
import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.application.port.MagicLinkRepository
import com.lumeserve.api.identity.internal.core.application.port.OAuthClientRepository
import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.application.port.SessionRepository
import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.MagicLinkId
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@TestComponent
class SweptRows(
    private val links: MagicLinkRepository,
    private val sessions: SessionRepository,
    private val authorizations: AuthorizationRepository,
    private val tokens: OAuthTokenRepository,
    private val clients: OAuthClientRepository,
    private val connections: ConnectionRepository,
    private val command: InCommand,
    private val db: DSLContext,
) {
    @Transactional
    @OutsideAccount
    fun insert(vararg rows: MagicLink) = rows.forEach(links::insert)

    @Transactional
    @OutsideAccount
    fun insert(vararg rows: Session) = rows.forEach(sessions::insert)

    @Transactional
    @OutsideAccount
    fun insert(vararg rows: Authorization) = rows.forEach(authorizations::insert)

    @Transactional
    @OutsideAccount
    fun insert(vararg rows: OAuthToken) = rows.forEach(tokens::insert)

    @Transactional
    @OutsideAccount
    fun insert(vararg rows: OAuthClient) = rows.forEach(clients::insert)

    fun insert(connection: Connection) =
        command.inAccount(connection.account) { connections.insert(connection) }

    fun purge(account: AccountId) =
        command.inAccount(account) {
            db.deleteFrom(CONNECTION).where(CONNECTION.ACCOUNT_ID.eq(account.value)).execute()
        }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun linksLeftOf(ids: Collection<MagicLinkId>): Set<MagicLinkId> =
        leftOf(MAGIC_LINK, MAGIC_LINK.ID, ids.map { it.value }).mapTo(HashSet(), ::MagicLinkId)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun sessionsLeftOf(ids: Collection<SessionId>): Set<SessionId> =
        leftOf(SESSION, SESSION.ID, ids.map { it.value }).mapTo(HashSet(), ::SessionId)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun authorizationsLeftOf(ids: Collection<AuthorizationId>): Set<AuthorizationId> =
        leftOf(OAUTH_AUTHORIZATION, OAUTH_AUTHORIZATION.ID, ids.map { it.value })
            .mapTo(HashSet(), ::AuthorizationId)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun tokensLeftOf(ids: Collection<OAuthTokenId>): Set<OAuthTokenId> =
        leftOf(OAUTH_TOKEN, OAUTH_TOKEN.ID, ids.map { it.value }).mapTo(HashSet(), ::OAuthTokenId)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun clientsLeftOf(ids: Collection<OAuthClientId>): Set<OAuthClientId> =
        leftOf(
            OAUTH_CLIENT,
            OAUTH_CLIENT.ID,
            ids.map { it.value },
        ).mapTo(HashSet(), ::OAuthClientId)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun tokensWithoutConnection(): Int =
        db.fetchCount(
            db
                .selectFrom(OAUTH_TOKEN)
                .whereNotExists(
                    db
                        .selectOne()
                        .from(
                            CONNECTION,
                        ).where(CONNECTION.ID.eq(OAUTH_TOKEN.CONNECTION_ID)),
                ),
        )

    private fun leftOf(
        table: Table<*>,
        id: Field<UUID?>,
        ids: Collection<UUID>,
    ): Set<UUID> =
        db.select(id).from(table).where(id.`in`(ids)).fetchSet { (it) ->
            checkNotNull(it)
        }
}
