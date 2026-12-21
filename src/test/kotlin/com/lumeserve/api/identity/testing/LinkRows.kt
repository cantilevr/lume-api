package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MAGIC_LINK
import com.lumeserve.api.identity.internal.core.application.service.PersonStore
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
class LinkRows(
    private val db: DSLContext,
    private val api: IdentityApi,
    private val store: PersonStore,
    private val sessions: SessionStore,
    private val clock: Clock,
) {
    @Transactional
    @OutsideAccount
    fun requestingHeld(
        email: Email,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) {
        CurrentCall(
            AnonymousActor,
            null,
            clock.instant(),
        ).around { store.requestSignInLink(email, null) }
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(
            release.await(WAIT_SECONDS, TimeUnit.SECONDS),
        ) { "The test never released the request" }
    }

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

    @Transactional
    @OutsideAccount
    fun signingInHeld(
        token: Token,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) {
        sessions.signIn(token, "lume-test")
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(
            release.await(WAIT_SECONDS, TimeUnit.SECONDS),
        ) { "The test never released the sign-in" }
    }

    @Transactional
    @OutsideAccount
    fun signingOutHeld(
        session: SessionId,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) = holding(held, release, holder) { sessions.signOut(session) }

    @Transactional
    @OutsideAccount
    fun touchingHeld(
        session: SessionId,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) = holding(held, release, holder) { check(sessions.touch(session)) { "$session wasn't due" } }

    @Transactional
    @OutsideAccount
    fun changingLanguageHeld(
        person: PersonId,
        language: Language,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) = holding(held, release, holder) { store.changeLanguage(person, Change.Set(language)) }

    private fun holding(
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
        work: () -> Unit,
    ) {
        work()
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the work" }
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
