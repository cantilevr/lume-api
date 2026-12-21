package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.OauthClientRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.CONNECTION
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_AUTHORIZATION
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_CLIENT
import com.lumeserve.api.identity.internal.core.application.port.OAuthClientRepository
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.platform.security.OAuthClientId
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class JooqOAuthClientRepository(
    private val db: DSLContext,
) : OAuthClientRepository {
    override fun find(id: OAuthClientId): OAuthClient? =
        db.selectFrom(OAUTH_CLIENT).where(OAUTH_CLIENT.ID.eq(id.value)).fetchOne(::clientOf)

    override fun findByClientId(clientId: ClientIdentifier): OAuthClient? =
        byClientId(clientId).fetchOne(::clientOf)

    override fun lockByClientId(clientId: ClientIdentifier): OAuthClient? =
        byClientId(clientId).forUpdate().fetchOne(::clientOf)

    override fun upsertDocument(client: OAuthClient): OAuthClient =
        insertOf(client)
            .onConflict(OAUTH_CLIENT.CLIENT_ID)
            .doUpdate()
            .set(OAUTH_CLIENT.NAME, client.name.value)
            .set(OAUTH_CLIENT.REDIRECT_URIS, urisOf(client))
            .set(OAUTH_CLIENT.FETCHED_AT, client.fetchedAt)
            .set(OAUTH_CLIENT.VERSION, OAUTH_CLIENT.VERSION.plus(1))
            .where(OAUTH_CLIENT.FETCHED_AT.lt(client.fetchedAt))
            .returning()
            .fetchOne(::clientOf)
            ?: checkNotNull(lockByClientId(client.clientId)) { "${client.clientId} vanished" }

    override fun insert(client: OAuthClient) {
        insertOf(client).execute()
    }

    override fun update(client: OAuthClient): Boolean =
        db
            .update(OAUTH_CLIENT)
            .set(OAUTH_CLIENT.NAME, client.name.value)
            .set(OAUTH_CLIENT.REDIRECT_URIS, urisOf(client))
            .set(OAUTH_CLIENT.FETCHED_AT, client.fetchedAt)
            .set(OAUTH_CLIENT.LAST_USED_AT, client.lastUsedAt)
            .set(OAUTH_CLIENT.VERSION, client.version + 1)
            .where(OAUTH_CLIENT.ID.eq(client.id.value))
            .and(OAUTH_CLIENT.VERSION.eq(client.version))
            .execute() == 1

    override fun deleteUnused(now: Instant): Int =
        db
            .deleteFrom(OAUTH_CLIENT)
            .where(OAUTH_CLIENT.LAST_USED_AT.le(now - OAuthClient.KEPT_UNUSED))
            .andNotExists(
                db.selectOne().from(CONNECTION).where(CONNECTION.CLIENT_ID.eq(OAUTH_CLIENT.ID)),
            ).andNotExists(
                db
                    .selectOne()
                    .from(OAUTH_AUTHORIZATION)
                    .where(OAUTH_AUTHORIZATION.CLIENT_ID.eq(OAUTH_CLIENT.CLIENT_ID)),
            ).execute()

    private fun byClientId(clientId: ClientIdentifier) =
        db.selectFrom(OAUTH_CLIENT).where(OAUTH_CLIENT.CLIENT_ID.eq(clientId.value))

    private fun insertOf(client: OAuthClient) =
        db
            .insertInto(OAUTH_CLIENT)
            .set(OAUTH_CLIENT.ID, client.id.value)
            .set(OAUTH_CLIENT.CLIENT_ID, client.clientId.value)
            .set(OAUTH_CLIENT.KIND, keyOf(client.kind))
            .set(OAUTH_CLIENT.NAME, client.name.value)
            .set(OAUTH_CLIENT.REDIRECT_URIS, urisOf(client))
            .set(OAUTH_CLIENT.FETCHED_AT, client.fetchedAt)
            .set(OAUTH_CLIENT.CREATED_AT, client.createdAt)
            .set(OAUTH_CLIENT.LAST_USED_AT, client.lastUsedAt)
            .set(OAUTH_CLIENT.VERSION, client.version)

    private fun urisOf(client: OAuthClient): Array<String?> =
        client.redirectUris.map(RedirectUri::value).toTypedArray()

    private fun clientOf(row: OauthClientRecord) =
        OAuthClient(
            OAuthClientId(row.id),
            ClientIdentifier.parse(row.clientId),
            kindOf(row.kind),
            ClientName.of(row.name),
            row.redirectUris.map { RedirectUri.of(it) },
            row.fetchedAt,
            row.createdAt,
            row.lastUsedAt,
            row.version,
        )

    private fun keyOf(kind: OAuthClientKind): String =
        when (kind) {
            OAuthClientKind.METADATA_DOCUMENT -> METADATA_DOCUMENT
            OAuthClientKind.REGISTERED -> REGISTERED
        }

    private fun kindOf(key: String): OAuthClientKind =
        when (key) {
            METADATA_DOCUMENT -> OAuthClientKind.METADATA_DOCUMENT
            REGISTERED -> OAuthClientKind.REGISTERED
            else -> error("unknown client kind $key")
        }

    private companion object {
        const val METADATA_DOCUMENT = "metadata-document"
        const val REGISTERED = "registered"
    }
}
