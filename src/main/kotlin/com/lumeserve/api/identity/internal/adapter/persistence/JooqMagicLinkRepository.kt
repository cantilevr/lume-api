package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.MagicLinkRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MAGIC_LINK
import com.lumeserve.api.identity.internal.core.application.port.MagicLinkRepository
import com.lumeserve.api.identity.internal.core.domain.LinkPurpose
import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class JooqMagicLinkRepository(
    private val db: DSLContext,
) : MagicLinkRepository {
    override fun lock(id: MagicLinkId): MagicLink? =
        db
            .selectFrom(MAGIC_LINK)
            .where(MAGIC_LINK.ID.eq(id.value))
            .forUpdate()
            .fetchOne(::linkOf)

    override fun findByTokenHash(hash: TokenHash): MagicLink? =
        db.selectFrom(MAGIC_LINK).where(MAGIC_LINK.TOKEN_HASH.eq(hash.value)).fetchOne(::linkOf)

    override fun lockLinksOf(person: PersonId): List<MagicLink> =
        db
            .selectFrom(MAGIC_LINK)
            .where(MAGIC_LINK.PERSON_ID.eq(person.value))
            .orderBy(MAGIC_LINK.ID)
            .forUpdate()
            .fetch(::linkOf)

    override fun insert(link: MagicLink) {
        db
            .insertInto(MAGIC_LINK)
            .set(MAGIC_LINK.ID, link.id.value)
            .set(MAGIC_LINK.PERSON_ID, link.person.value)
            .set(MAGIC_LINK.PURPOSE, keyOf(link.purpose))
            .set(MAGIC_LINK.CREATED_AT, link.createdAt)
            .set(MAGIC_LINK.TOKEN_HASH, link.tokenHash?.value)
            .set(MAGIC_LINK.ISSUED_AT, link.issuedAt)
            .set(MAGIC_LINK.EXPIRES_AT, link.expiresAt)
            .set(MAGIC_LINK.USED_AT, link.usedAt)
            .set(MAGIC_LINK.CANCELLED_AT, link.cancelledAt)
            .set(MAGIC_LINK.VERSION, link.version)
            .execute()
    }

    override fun update(link: MagicLink): Boolean =
        db
            .update(MAGIC_LINK)
            .set(MAGIC_LINK.TOKEN_HASH, link.tokenHash?.value)
            .set(MAGIC_LINK.ISSUED_AT, link.issuedAt)
            .set(MAGIC_LINK.EXPIRES_AT, link.expiresAt)
            .set(MAGIC_LINK.USED_AT, link.usedAt)
            .set(MAGIC_LINK.CANCELLED_AT, link.cancelledAt)
            .set(MAGIC_LINK.VERSION, link.version + 1)
            .where(MAGIC_LINK.ID.eq(link.id.value))
            .and(MAGIC_LINK.VERSION.eq(link.version))
            .execute() == 1

    override fun deleteDead(now: Instant): Int {
        val dead = now - MagicLink.KEPT_DEAD
        val closed = DSL.least(MAGIC_LINK.USED_AT, MAGIC_LINK.CANCELLED_AT, MAGIC_LINK.EXPIRES_AT)
        val neverIssued =
            MAGIC_LINK.ISSUED_AT.isNull.and(MAGIC_LINK.CREATED_AT.le(dead - MagicLink.NEVER_ISSUED))
        val locked =
            db
                .select(MAGIC_LINK.ID)
                .from(MAGIC_LINK)
                .where(closed.le(dead))
                .or(neverIssued)
                .orderBy(MAGIC_LINK.ID)
                .forUpdate()
        return db.deleteFrom(MAGIC_LINK).where(MAGIC_LINK.ID.`in`(locked)).execute()
    }

    private fun linkOf(row: MagicLinkRecord) =
        MagicLink(
            MagicLinkId(row.id),
            PersonId(row.personId),
            purposeOf(row.purpose),
            row.createdAt,
            row.tokenHash?.let(::TokenHash),
            row.issuedAt,
            row.expiresAt,
            row.usedAt,
            row.cancelledAt,
            row.version,
        )

    private fun keyOf(purpose: LinkPurpose): String =
        when (purpose) {
            LinkPurpose.SIGN_IN -> SIGN_IN
            LinkPurpose.INVITE -> INVITE
        }

    private fun purposeOf(key: String): LinkPurpose =
        when (key) {
            SIGN_IN -> LinkPurpose.SIGN_IN
            INVITE -> LinkPurpose.INVITE
            else -> error("unknown link purpose $key")
        }

    private companion object {
        const val SIGN_IN = "sign-in"
        const val INVITE = "invite"
    }
}
