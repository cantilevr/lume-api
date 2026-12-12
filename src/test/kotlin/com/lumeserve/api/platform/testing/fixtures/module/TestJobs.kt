package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.AccountId
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.boot.test.context.TestComponent
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
class TestJobs(
    private val dispatcher: Dispatcher,
) {
    val dailyRuns = AtomicInteger()
    val calls = CopyOnWriteArrayList<CurrentCall>()

    @SchedulerLock(name = DAILY)
    fun daily(
        started: CountDownLatch,
        release: CountDownLatch,
    ) {
        dailyRuns.incrementAndGet()
        started.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the job" }
    }

    @SchedulerLock(name = SENDS, lockAtLeastFor = "PT0S")
    fun sends(account: AccountId) {
        calls += dispatcher.send(TestCommand(account))
    }

    @SchedulerLock(name = SENDS_PRODUCT, lockAtLeastFor = "PT0S")
    fun sendsProduct(account: AccountId) {
        calls += dispatcher.send(TestProductCommand(account))
    }

    @SchedulerLock(name = SUCCEEDS, lockAtLeastFor = "PT0S")
    fun succeeds() = Unit

    @SchedulerLock(name = FAILS, lockAtLeastFor = "PT0S")
    fun fails(): Unit = error("The job failed")

    @SchedulerLock(name = COUNTS, lockAtLeastFor = "PT0S")
    fun counts(): Int? = COUNTED

    @SchedulerLock(name = NEVER_RUNS)
    fun neverRuns() = Unit

    companion object {
        const val DAILY = "test-daily"
        const val SENDS = "test-sends"
        const val SENDS_PRODUCT = "test-sends-product"
        const val SUCCEEDS = "test-succeeds"
        const val FAILS = "test-fails"
        const val NEVER_RUNS = "test-never-runs"
        const val COUNTS = "test-counts"
        const val COUNTED = 3
        const val WAIT_SECONDS = 10L
    }
}
