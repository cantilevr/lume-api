package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.command.Query
import com.lumeserve.api.platform.jobs.Jobs
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.WebFixtures
import com.lumeserve.api.platform.testing.fixtures.module.FailingQuery
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestQuery
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCases
import com.lumeserve.api.platform.web.Http
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import io.micrometer.tracing.Tracer
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalManagementPort
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.mock.env.MockEnvironment
import java.time.Clock
import java.util.UUID

@IntegrationTest
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = ["management.server.port=0"])
@Import(
    TestDatabase::class,
    TestClock::class,
    TestUseCases::class,
    TestGates::class,
    WebFixtures::class,
)
class MetricsTest(
    @LocalServerPort port: Int,
    @LocalManagementPort managementPort: Int,
    private val dispatcher: Dispatcher,
    private val gates: TestGates,
    private val clock: Clock,
    private val beans: ListableBeanFactory,
) {
    private val public = Http(port)
    private val management = Http(managementPort)

    @Test
    fun `the management port shows the request and runtime meters`() {
        // given
        public.get("/fixture/call")

        // when
        val metrics = scrape()

        // then
        metrics shouldContain """http_server_requests_seconds_count{"""
        metrics shouldContain """uri="/fixture/call""""
        metrics shouldContain "jvm_memory_used_bytes"
        metrics shouldContain "jvm_gc_"
        metrics shouldContain "jvm_threads_live_threads"
        metrics shouldContain "process_cpu_usage"
        metrics shouldContain "hikaricp_connections_active"
        metrics shouldContain "logback_events_total"
    }

    @Test
    fun `each job's interval is scraped from its cron's default, a day for the daily ones`() {
        // given
        val jobs = jobsIn("lume_job_last_success_seconds") - EVERY_MINUTE

        // when
        val intervals =
            scrapeFromDefaults()
                .lines()
                .filter { it.startsWith("lume_job_interval_seconds{") }

        // then
        jobs shouldBe DAILY_JOBS
        intervals shouldContainExactlyInAnyOrder
            jobs.map { """lume_job_interval_seconds{job="$it"} 86400.0""" } +
            EVERY_MINUTE.map { """lume_job_interval_seconds{job="$it"} 60.0""" }
    }

    @Test
    fun `each use case is timed by its outcome`() {
        // given
        val account = AccountId(UUID.randomUUID())
        val allowed = aPerson()
        gates.grant(allowed, account, TestPermissions.WIDGETS_READ)
        gates.grant(allowed, account, TestPermissions.WIDGETS_BREAK)

        // when
        ask(TestQuery(account), by = allowed)
        runCatching { ask(TestQuery(account), by = aPerson()) }
        runCatching { ask(FailingQuery(account), by = allowed) }

        // then
        val series =
            scrape()
                .lines()
                .filter { it.startsWith("lume_use_case_seconds_count{") }
                .map { it.substringBefore("}") + "}" }
        series shouldContain
            """lume_use_case_seconds_count{outcome="done",use_case="account:widgets:read"}"""
        series shouldContain
            """lume_use_case_seconds_count{outcome="refused",use_case="account:widgets:read"}"""
        series shouldContain
            """lume_use_case_seconds_count{outcome="failed",use_case="account:widgets:break"}"""
    }

    @Test
    fun `a use case's timer carries no error tag`() {
        // given
        val account = AccountId(UUID.randomUUID())

        // when
        runCatching { ask(TestQuery(account), by = aPerson()) }

        // then
        scrape().lines().filter { it.startsWith("lume_use_case_seconds") }.forEach {
            it shouldNotContain "error="
        }
    }

    @Test
    fun `no timer keeps a histogram`() {
        // given
        public.get("/fixture/call")

        // when
        val metrics = scrape()

        // then
        metrics.lines().filter { "_bucket{" in it }.shouldBeEmpty()
    }

    private fun scrape(): String {
        val response = management.get("/actuator/prometheus")
        response.statusCode() shouldBe 200
        return response.body()
    }

    private fun <R> ask(
        query: Query<R>,
        by: PersonActor,
    ): R = CurrentCall(by, null, clock.instant()).around { dispatcher.ask(query) }

    private fun aPerson() = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

    private fun scrapeFromDefaults(): String {
        val meters = PrometheusMeterRegistry(PrometheusConfig.DEFAULT)
        Jobs(clock, meters, beans, Tracer.NOOP, MockEnvironment()).afterSingletonsInstantiated()
        return meters.scrape()
    }

    private fun jobsIn(metric: String): Set<String> =
        scrape()
            .lines()
            .filter { it.startsWith("$metric{") }
            .map { it.substringAfter("job=\"").substringBefore("\"") }
            .toSet()

    private companion object {
        val EVERY_MINUTE = setOf("retry-events", "sweep-limits")
        val DAILY_JOBS =
            setOf(
                "sweep-dead-links",
                "sweep-ended-sessions",
                "sweep-oauth",
                "sweep-unused-logos",
                "sweep-unused-photos",
                "sweep-unused-cellar-files",
                "delete-old-commands",
                "delete-delivered-events",
            )
    }
}
