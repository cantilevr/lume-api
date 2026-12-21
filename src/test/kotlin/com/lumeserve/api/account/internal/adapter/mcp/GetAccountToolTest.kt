package com.lumeserve.api.account.internal.adapter.mcp

import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestAgent
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.testing.McpTest
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(AccountFixtures::class, IdentityFixtures::class)
class GetAccountToolTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val signedIn: SessionBuilder,
) : McpTest(client) {
    private val account by lazy {
        accounts.anAccount(
            name = AccountName.of("Garrafeira Nacional"),
            products = setOf(Module.CELLAR),
            languages = Languages.of(listOf(Language.of("pt"), Language.of("en"))),
        )
    }
    private val owner by lazy { people.anOwner(account.id) }
    private val agent by lazy { agents.aConnection(account.id, owner) }

    @Test
    fun `lists the tool read-only, with its schemas, with no session, private for 5 minutes`() {
        // when
        val response = send(LIST, emptyMap(), bearer(agent.access.value))

        // then
        response.expectHeader().doesNotExist("Mcp-Session-Id")
        val listed = resultOf(response)
        listed["cacheScope"] shouldBe "private"
        listed["ttlMs"] shouldBe 300_000
        toolsOf(listed).single { it["name"] == "account_get_account" } shouldBe
            mapOf(
                "name" to "account_get_account",
                "title" to "Read the account",
                "description" to DESCRIPTION,
                "inputSchema" to committed("account_get_account", "input"),
                "outputSchema" to committed("account_get_account", "output"),
                "annotations" to
                    mapOf(
                        "readOnlyHint" to true,
                        "destructiveHint" to false,
                        "idempotentHint" to false,
                        "openWorldHint" to false,
                    ),
            )
    }

    @Test
    fun `answers what GET accounts answers, with the agent's permissions only`() {
        // given
        val endpoint = endpointsAnswer(account, owner)

        // when
        val result = callTool("account_get_account", emptyMap(), agent.access.value)

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer shouldBe
            endpoint +
            (
                "permissions" to
                    listOf(
                        "account:accounts:view",
                        "cellar:wines:add",
                        "cellar:wines:change",
                        "cellar:wines:list",
                        "cellar:wines:publish",
                        "cellar:wines:remove",
                        "cellar:wines:unpublish",
                        "cellar:wines:view",
                    )
            )
        answer["languages"] shouldBe listOf("pt", "en")
        answer["products"] shouldBe listOf("cellar")
    }

    @Test
    fun `refuses an agent whose person may no longer connect agents, as a tool error`() {
        // given
        val agent = agent
        people.removeMembership(account.id, owner)

        // when
        val result = callTool("account_get_account", emptyMap(), agent.access.value)

        // then
        val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
        problem["status"] shouldBe 403
        problem["code"] shouldBe "access.denied"
    }

    @Test
    fun `offers no tool that changes the account`() {
        // when
        val listed = listTools(agent.access.value)

        // then
        toolsOf(listed)
            .map { it["name"] as String }
            .filter { it.startsWith("account_") } shouldContainExactly
            listOf("account_get_account")
    }

    @Nested
    @Isolated
    @ExtendWith(OutputCaptureExtension::class)
    inner class `Logging` {
        @Test
        fun `a call runs as the agent`(output: CapturedOutput) {
            // given
            val agent = agent

            // when
            callTool("account_get_account", emptyMap(), agent.access.value)

            // then
            val line = LogLines.requestLine(output)
            line.text("actor") shouldBe actorOf(agent)
            line.text("tool") shouldBe "account_get_account"
        }
    }

    private fun endpointsAnswer(
        account: Account,
        person: TestPerson,
    ): Map<String, Any?> =
        client
            .get()
            .uri("/accounts/{accountId}", account.id.value)
            .headers(signedIn.signedIn(person))
            .exchange()
            .expectStatus()
            .isOk
            .expectBody<Map<String, Any?>>()
            .returnResult()
            .responseBody
            .shouldNotBeNull()

    private fun toolsOf(listed: Map<String, Any?>): List<Map<*, *>> =
        (listed["tools"] as List<*>).map { it as Map<*, *> }

    private fun actorOf(agent: TestAgent) = "agent:${agent.connection.id.value}"

    private companion object {
        const val DESCRIPTION =
            "Read the lume account you're connected to: its name, its languages (the first is " +
                "its main one, and any text you write, such as a wine's name, may be in these " +
                "only), the products it has on, and the permissions you hold in it. Call it first."
    }
}
