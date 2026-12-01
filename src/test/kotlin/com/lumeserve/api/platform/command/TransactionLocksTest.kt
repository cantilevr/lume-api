package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.module.Locking
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
@Import(TestDatabase::class, Locking::class)
class TransactionLocksTest(
    private val locking: Locking,
) {
    @Test
    fun `a lock is held by its transaction until it ends`() {
        // given
        val key = "key-${UUID.randomUUID()}"
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pool = Executors.newSingleThreadExecutor()
        val holder = pool.submit { locking.holding(LockSpace.SIGN_IN_EMAIL, key, held, release) }
        held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

        // when
        val whileHeld = locking.isFree(LockSpace.SIGN_IN_EMAIL, key)
        val otherSpace = locking.isFree(LockSpace.INVITE_EMAIL, key)
        release.countDown()
        holder.get()
        pool.close()
        val afterwards = locking.isFree(LockSpace.SIGN_IN_EMAIL, key)

        // then
        whileHeld shouldBe false
        otherSpace shouldBe true
        afterwards shouldBe true
    }

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
