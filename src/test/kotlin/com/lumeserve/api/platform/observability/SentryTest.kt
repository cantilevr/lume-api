package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.LeakingController
import com.lumeserve.api.platform.testing.fixtures.SentryEvents
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.ThrowingFilter
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.slf4j.LoggerFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import java.util.UUID

@IntegrationTest
@SpringBootTest(
    webEnvironment = RANDOM_PORT,
    properties = ["sentry.dsn=https://key@sentry.invalid/1"],
)
@Import(LeakingController::class, ThrowingFilter::class, SentryEvents::class, TestDatabase::class)
@Isolated
class SentryTest(
    @LocalServerPort port: Int,
    private val sentry: SentryEvents,
) {
    private val http = Http(port)

    @Test
    fun `an error logged outside a request reaches Sentry masked too`() {
        // given
        val marker = UUID.randomUUID().toString()

        // when
        LoggerFactory
            .getLogger(
                SentryTest::class.java,
            ).error("Couldn't reach {}, {}", LeakingController.EMAIL, marker)

        // then
        val (event, json) = sentry.containing(marker).single()
        json shouldNotContain LeakingController.EMAIL
        event.message?.formatted.orEmpty() shouldContain "Couldn't reach ***"
    }

    @Test
    fun `an unexpected error in a filter reaches Sentry once, without its path`() {
        // when
        http.get(ThrowingFilter.PATH)

        // then
        val (event, json) = sentry.containing("A filter failed").single()
        json shouldNotContain LeakingController.EMAIL
        json shouldNotContain ThrowingFilter.PATH
        event.transaction.shouldBeNull()
    }

    @Test
    fun `an unexpected error reaches Sentry once, with personal data masked`() {
        // given
        val marker = UUID.randomUUID().toString()

        // when
        val response = http.get("/fixture/leak/$marker")

        // then
        val events = sentry.containing(marker)
        events shouldHaveSize 1
        val (event, json) = events.single()
        json shouldNotContain LeakingController.EMAIL
        json shouldNotContain LeakingController.PHONE_DIGITS
        event.exceptions
            .orEmpty()
            .single()
            .value
            .orEmpty() shouldContain
            "Key (email)=(***) with phone ***"
        event.breadcrumbs.orEmpty().any { "Saw *** and ***" in it.message.orEmpty() } shouldBe true
        event.request.shouldBeNull()
        event.getTag("trace_id") shouldBe
            response.headers().firstValue(TraceIdFilter.HEADER).orElseThrow()
        event.getTag("actor") shouldBe "anonymous"
    }
}
