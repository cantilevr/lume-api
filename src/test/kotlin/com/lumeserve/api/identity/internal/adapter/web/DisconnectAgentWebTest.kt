package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID
import java.util.function.Consumer

@Import(IdentityFixtures::class, AccountFixtures::class)
class DisconnectAgentWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val agents: AgentBuilder,
    private val connections: ConnectionRows,
) : WebTest(client) {
    private val account by lazy { accounts.anAccount().id }
    private val owner by lazy { people.anOwner(account) }

    @Test
    fun `answers 204 and ends the agent's connection`() {
        // given
        val agent = agents.aConnection(account, owner)
        val id = agent.connection.id.value

        // when
        val response = disconnect(id.toString())

        // then
        response.expectStatus().isNoContent
        connections
            .find(account, agent.connection.id)
            .shouldNotBeNull()
            .endReason shouldBe ConnectionEndReason.DISCONNECTED
    }

    @Test
    fun `answers 404 for an agent the account doesn't have`() {
        disconnect(UUID.randomUUID().toString())
            .expectStatus()
            .isNotFound
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("identity.agent.not_found")
    }

    @Test
    fun `answers 400 for an id that isn't a UUID, naming it`() {
        disconnect("not-an-id")
            .expectStatus()
            .isBadRequest
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.malformed")
            .jsonPath("$.errors[0].field")
            .isEqualTo("connectionId")
            .jsonPath("$.errors[0].code")
            .isEqualTo("request.field.malformed")
    }

    @Test
    fun `answers 401 without a session`() {
        client
            .delete()
            .uri(AGENT, account.value, UUID.randomUUID())
            .headers(idempotencyKey())
            .exchange()
            .expectStatus()
            .isUnauthorized
    }

    private fun disconnect(id: String): RestTestClient.ResponseSpec =
        client
            .delete()
            .uri(AGENT, account.value, id)
            .headers(signedIn.signedIn(owner))
            .headers(idempotencyKey())
            .exchange()

    private fun idempotencyKey() =
        Consumer<HttpHeaders> {
            it.set("Idempotency-Key", CommandId.new(Clock.systemUTC()).value.toString())
        }

    private companion object {
        const val AGENT = "/accounts/{accountId}/identity/agents/{connectionId}"
    }
}
