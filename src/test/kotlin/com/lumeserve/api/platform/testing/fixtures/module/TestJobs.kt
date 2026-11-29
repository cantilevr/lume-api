package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.jobs.Jobs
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
    private val jobs: Jobs,
    private val dispatcher: Dispatcher,
) {
    val dailyRuns = AtomicInteger()
    val calls = CopyOnWriteArrayList<CurrentCall>()

    @SchedulerLock(name = DAILY)
    fun daily(
        started: CountDownLatch,
        release: CountDownLatch,
    ) = jobs.run(DAILY) {
        dailyRuns.incrementAndGet()
        started.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the job" }
    }

    @SchedulerLock(name = SENDS, lockAtLeastFor = "PT0S")
    fun sends(account: AccountId) =
        jobs.run(SENDS) { calls += dispatcher.send(TestCommand(account)) }

    @SchedulerLock(name = SUCCEEDS, lockAtLeastFor = "PT0S")
    fun succeeds() = jobs.run(SUCCEEDS) {}

    @SchedulerLock(name = FAILS, lockAtLeastFor = "PT0S")
    fun fails() = jobs.run(FAILS) { error("The job failed") }

    @SchedulerLock(name = NEVER_RUNS)
    fun neverRuns() = jobs.run(NEVER_RUNS) {}

    companion object {
        const val DAILY = "test-daily"
        const val SENDS = "test-sends"
        const val SUCCEEDS = "test-succeeds"
        const val FAILS = "test-fails"
        const val NEVER_RUNS = "test-never-runs"
        const val WAIT_SECONDS = 10L
    }
}
