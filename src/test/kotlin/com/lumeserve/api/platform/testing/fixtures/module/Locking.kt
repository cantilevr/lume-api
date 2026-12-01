package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.LockSpace
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.command.TransactionLocks
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@TestComponent
class Locking(
    private val locks: TransactionLocks,
    private val db: DSLContext,
) {
    @Transactional
    @OutsideAccount
    fun holding(
        space: LockSpace,
        key: String,
        held: CountDownLatch,
        release: CountDownLatch,
    ) {
        locks.lock(space, key)
        held.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the lock" }
    }

    @Transactional
    @OutsideAccount
    fun isFree(
        space: LockSpace,
        key: String,
    ): Boolean =
        db
            .fetchSingle("select pg_try_advisory_xact_lock(?, hashtext(?))", space.number, key)
            .get(0, Boolean::class.java)

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
