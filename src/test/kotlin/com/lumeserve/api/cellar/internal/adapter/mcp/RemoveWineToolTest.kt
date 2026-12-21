package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestAgent
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.testing.McpTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class RemoveWineToolTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
    private val commands: CommandRows,
) : McpTest(client) {
    @Test
    fun `lists the tool destructive and idempotent, with its schemas and description`() {
        // given
        val (_, _, agent) = aSeller()

        // when
        val listed = listTools(agent.access.value)

        // then
        toolsOf(listed).single { it["name"] == "cellar_remove_wine" } shouldBe
            mapOf(
                "name" to "cellar_remove_wine",
                "title" to "Remove a wine",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_remove_wine", "input"),
                "outputSchema" to mapOf("type" to "object"),
                "annotations" to
                    mapOf(
                        "readOnlyHint" to false,
                        "destructiveHint" to true,
                        "idempotentHint" to true,
                        "openWorldHint" to false,
                    ),
            )
    }

    @Test
    fun `removes the wine at the version it read, answering nothing, as the endpoint does`() {
        // given
        val (account, owner, agent) = aSeller()
        val id = wines.aPublishedWine(account).listing.id

        // when
        val result = callTool("cellar_remove_wine", remove(id.value), agent.access.value)

        // then
        result.shouldBeInstanceOf<ToolResult.Answered>().structured shouldBe emptyMap()
        wines.load(account, id).shouldBeNull()
        client
            .get()
            .uri("/accounts/{accountId}/cellar/wines/{wineId}", account.value, id.value)
            .headers(signedIn.signedIn(owner))
            .exchange()
            .expectStatus()
            .isNotFound
    }

    @Test
    fun `logs the removal as the agent's person, through its connection`() {
        // given
        val (account, owner, agent) = aSeller()
        val id = wines.aWine(account).listing.id

        // when
        callTool("cellar_remove_wine", remove(id.value), agent.access.value)
            .shouldBeInstanceOf<ToolResult.Answered>()

        // then
        val logged =
            commands
                .ids(account)
                .mapNotNull { commands.logged(account, CommandId(it)) }
                .single { it.actorKind == "agent" }
        logged.name shouldBe "cellar:wines:remove"
        logged.person shouldBe owner.person.id.value
        logged.connection shouldBe agent.connection.id.value
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @Test
        fun `a repeat of a removal that landed finds the wine gone`() {
            // given
            val (account, _, agent) = aSeller()
            val id = wines.aWine(account).listing.id
            callTool("cellar_remove_wine", remove(id.value), agent.access.value)
                .shouldBeInstanceOf<ToolResult.Answered>()

            // when
            val repeat = callTool("cellar_remove_wine", remove(id.value), agent.access.value)

            // then
            val problem = repeat.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 404
            problem["code"] shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `a stale version, keeping the wine`() {
            // given
            val (account, _, agent) = aSeller()
            val id = wines.aWine(account).listing.id

            // when
            val result =
                callTool(
                    "cellar_remove_wine",
                    remove(id.value) + ("version" to 3),
                    agent.access.value,
                )

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 409
            problem["code"] shouldBe "conflict.stale"
            wines.load(account, id).shouldNotBeNull()
        }
    }

    @Test
    fun `with Cellar off, a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val result = callTool("cellar_remove_wine", remove(UUID.randomUUID()), agent.access.value)

        // then
        result.shouldBeInstanceOf<ToolResult.Refused>().problem["code"] shouldBe "product.off"
    }

    private fun aSeller(): Triple<AccountId, TestPerson, TestAgent> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        val owner = people.anOwner(account)
        return Triple(account, owner, agents.aConnection(account, owner))
    }

    private fun remove(wineId: UUID): Map<String, Any?> = mapOf("wineId" to wineId, "version" to 0)

    private fun toolsOf(listed: Map<String, Any?>): List<Map<*, *>> =
        (listed["tools"] as List<*>).map { it as Map<*, *> }

    private companion object {
        const val DESCRIPTION =
            "Remove a wine of the account's catalogue, a draft or published, with its offers, " +
                "texts, photo and technical sheet, by its `wineId`, with the `version` " +
                "cellar_get_wine answered. It can't be undone, so ask the seller first. A wine " +
                "the catalogue doesn't have is refused as `cellar.wine.not_found`: removed " +
                "already, perhaps by this very call, or never there, so look for it with " +
                "cellar_list_wines before telling the seller it's gone. A stale version is " +
                "refused as `conflict.stale`: the wine changed since you read it, so read it " +
                "again before removing it. Photos and technical sheets are handled only in " +
                "Console."
    }
}
