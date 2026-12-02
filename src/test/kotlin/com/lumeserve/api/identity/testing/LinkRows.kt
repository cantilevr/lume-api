package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MAGIC_LINK
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.MagicLinkId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
class LinkRows(
    private val db: DSLContext,
    private val api: IdentityApi,
) {
    @Transactional
    @OutsideAccount
    fun issuingHeld(
        link: MagicLinkId,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) {
        checkNotNull(api.issueLink(link))
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the issue" }
    }

    fun waitingBehind(holder: Int): Int =
        db
            .fetchSingle(
                "select count(*) from pg_stat_activity where ? = any(pg_blocking_pids(pid))",
                holder,
            ).get(0, Int::class.java)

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

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
