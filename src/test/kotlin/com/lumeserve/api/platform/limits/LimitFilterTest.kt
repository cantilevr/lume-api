package com.lumeserve.api.platform.limits

import com.lumeserve.api.platform.observability.CallAttributes
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.security.anAgent
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.WebFixtures
import com.lumeserve.api.platform.web.Http
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalManagementPort
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

@IntegrationTest
@SpringBootTest(
    webEnvironment = RANDOM_PORT,
    properties = [
        "management.server.port=0",
        "lume.limits.people-per-minute=3",
        "lume.limits.agents-per-minute=3",
        "lume.limits.anonymous-per-minute=2",
    ],
)
@Import(TestDatabase::class, TestClock::class, WebFixtures::class)
@Isolated
class LimitFilterTest(
    @LocalServerPort port: Int,
    @LocalManagementPort managementPort: Int,
    private val filter: LimitFilter,
    private val meters: MeterRegistry,
    private val json: JsonMapper,
    private val clock: Clock,
) {
    private val api = Http(port)
    private val management = Http(managementPort)

    @Test
    fun `a person over their limit is refused with request too_many and when to try again`() {
        // given
        val person = aPerson()
        repeat(3) { filtered(person, "/accounts/${UUID.randomUUID()}").passed shouldBe true }

        // when
        val refused = filtered(person, "/accounts/${UUID.randomUUID()}")

        // then
        refused.passed shouldBe false
        refused.response.status shouldBe 429
        refused.response.contentType shouldBe "application/problem+json"
        val body = bodyOf(refused.response)
        body["code"].asString() shouldBe "request.too_many"
        val retryAfter = body["params"]["retryAfter"].asLong()
        refused.response.getHeader("Retry-After") shouldBe retryAfter.toString()
        (retryAfter > 0) shouldBe true
    }

    @Test
    fun `another person isn't refused for someone else's calls`() {
        // given
        val person = aPerson()
        repeat(4) { filtered(person, "/me") }

        // then
        filtered(aPerson(), "/me").passed shouldBe true
    }

    @Test
    fun `an account's agents count together, by the account, and are refused over its limit`() {
        // given
        val account = AccountId(UUID.randomUUID())
        repeat(3) { filtered(anAgent(account), "/mcp").passed shouldBe true }
        val agents = refusedCount("agents")

        // when
        val refused = filtered(anAgent(account), "/mcp")

        // then
        refused.passed shouldBe false
        refused.response.status shouldBe 429
        bodyOf(refused.response)["code"].asString() shouldBe "request.too_many"
        refusedCount("agents") shouldBe agents + 1
        filtered(anAgent(AccountId(UUID.randomUUID())), "/mcp").passed shouldBe true
    }

    @Test
    fun `an agent isn't counted with its person`() {
        // given
        val agent = anAgent(AccountId(UUID.randomUUID()))
        val person = PersonActor(agent.person, SessionId(UUID.randomUUID()))
        repeat(3) { filtered(agent, "/mcp") }

        // when
        val passed = filtered(person, "/me").passed

        // then
        passed shouldBe true
    }

    @Test
    fun `the admin and the system are never limited`() {
        // when
        val admin = (1..5).map { filtered(AdminActor, "/admin/accounts").passed }
        val system = (1..5).map { filtered(SystemActor, "/me").passed }

        // then
        admin.all { it } shouldBe true
        system.all { it } shouldBe true
    }

    @Test
    fun `an anonymous caller over its limit from one address is refused the same way`() {
        // given
        val address = anAddress()
        repeat(2) { api.get(PATH, from(address)).statusCode() shouldBe 200 }

        // when
        val refused = api.get(PATH, from(address))

        // then
        refused.statusCode() shouldBe 429
        val body = json.readTree(refused.body())
        body["code"].asString() shouldBe "request.too_many"
        refused.headers().firstValue("Retry-After").get() shouldBe
            body["params"]["retryAfter"].asLong().toString()
        api.get(PATH, from(anAddress())).statusCode() shouldBe 200
    }

    @Test
    fun `an IPv6 address counts by its 64 bit prefix`() {
        // given
        val prefix = "2001:db8:${next.incrementAndGet().toString(16)}:0"
        api.get(PATH, from("$prefix::1")).statusCode() shouldBe 200
        api.get(PATH, from("$prefix::2")).statusCode() shouldBe 200

        // when
        val refused = api.get(PATH, from("$prefix:aaaa:bbbb:cccc:dddd"))

        // then
        refused.statusCode() shouldBe 429
    }

    @Test
    fun `an anonymous request without CF-Connecting-IP isn't counted by address`() {
        // when
        val statuses = (1..5).map { api.get(PATH).statusCode() }

        // then
        statuses shouldBe List(5) { 200 }
    }

    @Test
    fun `the token and revoke endpoints aren't counted by address`() {
        // given
        val address = anAddress()

        // when
        val token = (1..5).map { filtered(AnonymousActor, "/oauth/token", address).passed }
        val revoke = (1..5).map { filtered(AnonymousActor, "/oauth/revoke", address).passed }

        // then
        token.all { it } shouldBe true
        revoke.all { it } shouldBe true
    }

    @Test
    fun `a refusal on an OAuth path answers OAuth's error, with Retry-After in seconds`() {
        // given
        val address = anAddress()
        repeat(2) { filtered(AnonymousActor, "/oauth/register", address) }

        // when
        val refused = filtered(AnonymousActor, "/oauth/register", address)

        // then
        refused.passed shouldBe false
        refused.response.status shouldBe 429
        refused.response.contentType shouldBe "application/json"
        refused.response.contentAsString shouldBe """{"error":"temporarily_unavailable"}"""
        val retryAfter =
            refused.response
                .getHeader("Retry-After")
                .shouldNotBeNull()
                .toLong()
        (retryAfter > 0) shouldBe true
        refused.request.getAttribute(CallAttributes.REFUSAL_CODE) shouldBe "request.too_many"
    }

    @Test
    fun `each refusal counts in lume limit refused, tagged with its rule`() {
        // given
        val people = refusedCount("people")
        val anonymous = refusedCount("anonymous")
        val person = aPerson()
        val address = anAddress()

        // when
        repeat(4) { filtered(person, "/me") }
        repeat(4) { api.get(PATH, from(address)) }

        // then
        refusedCount("people") shouldBe people + 1
        refusedCount("anonymous") shouldBe anonymous + 2
        management.get("/actuator/prometheus").body() shouldContain
            """lume_limit_refused_total{rule="anonymous"}"""
    }

    @Test
    fun `the management port isn't counted`() {
        // given
        val address = anAddress()

        // when
        repeat(5) {
            management.get("/actuator/health/liveness", from(address)).statusCode() shouldBe 200
        }

        // then
        api.get(PATH, from(address)).statusCode() shouldBe 200
    }

    private fun filtered(
        actor: Actor,
        path: String,
        address: String? = null,
    ): Filtered {
        val request = MockHttpServletRequest("GET", path)
        address?.let { request.addHeader("CF-Connecting-IP", it) }
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()
        CurrentCall(
            actor,
            null,
            clock.instant(),
        ).around { filter.doFilter(request, response, chain) }
        return Filtered(chain.request != null, request, response)
    }

    private fun bodyOf(response: MockHttpServletResponse): JsonNode =
        json.readTree(response.contentAsString)

    private fun refusedCount(rule: String): Double =
        meters
            .find("lume.limit.refused")
            .tag("rule", rule)
            .counter()
            ?.count() ?: 0.0

    private fun aPerson() = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

    private fun anAddress(): String {
        val n = next.incrementAndGet()
        return "198.51.${n / 256}.${n % 256}"
    }

    private fun from(address: String) = mapOf("CF-Connecting-IP" to address)

    private data class Filtered(
        val passed: Boolean,
        val request: MockHttpServletRequest,
        val response: MockHttpServletResponse,
    )

    private companion object {
        const val PATH = "/fixture/call"
        val next = AtomicInteger()
    }
}
