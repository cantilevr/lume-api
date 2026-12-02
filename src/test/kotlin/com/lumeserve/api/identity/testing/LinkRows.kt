package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.MagicLinkId
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MAGIC_LINK
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import java.time.Instant

@TestComponent
class LinkRows(
    private val db: DSLContext,
) {
    fun tokenHashOf(link: MagicLinkId): ByteArray? =
        db
            .select(MAGIC_LINK.TOKEN_HASH)
            .from(MAGIC_LINK)
            .where(MAGIC_LINK.ID.eq(link.value))
            .fetchOne { (hash) -> hash }

    fun markUsed(
        link: MagicLinkId,
        at: Instant,
    ) {
        db
            .update(MAGIC_LINK)
            .set(MAGIC_LINK.USED_AT, at)
            .set(MAGIC_LINK.VERSION, MAGIC_LINK.VERSION.plus(1))
            .where(MAGIC_LINK.ID.eq(link.value))
            .execute()
    }
}
