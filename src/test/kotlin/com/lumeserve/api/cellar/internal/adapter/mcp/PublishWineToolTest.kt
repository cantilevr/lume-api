package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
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
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class PublishWineToolTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
    private val commands: CommandRows,
) : McpTest(client) {
    @Test
    fun `lists the tool idempotent, with its schemas and description`() {
        // given
        val (_, _, agent) = aSeller()

        // when
        val listed = listTools(agent.access.value)

        // then
        toolsOf(listed).single { it["name"] == "cellar_publish_wine" } shouldBe
            mapOf(
                "name" to "cellar_publish_wine",
                "title" to "Publish a wine",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_publish_wine", "input"),
                "outputSchema" to committed("cellar_publish_wine", "output"),
                "annotations" to
                    mapOf(
                        "readOnlyHint" to false,
                        "destructiveHint" to false,
                        "idempotentHint" to true,
                        "openWorldHint" to false,
                    ),
            )
    }

    @Test
    fun `publishes a complete draft at the version it read, answering what the endpoint answers`() {
        // given
        val (account, owner, agent) = aSeller()
        val id = aCompleteDraft(account)

        // when
        val result = callTool("cellar_publish_wine", publish(id), agent.access.value)

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer shouldBe endpointsAnswer(owner, account, id)
        answer["status"] shouldBe "PUBLISHED"
        answer["version"] shouldBe 1
    }

    @Test
    fun `logs the publishing as the agent's person, through its connection`() {
        // given
        val (account, owner, agent) = aSeller()
        val id = aCompleteDraft(account)

        // when
        callTool("cellar_publish_wine", publish(id), agent.access.value)
            .shouldBeInstanceOf<ToolResult.Answered>()

        // then
        val logged =
            commands
                .ids(account)
                .mapNotNull { commands.logged(account, CommandId(it)) }
                .single { it.actorKind == "agent" }
        logged.name shouldBe "cellar:wines:publish"
        logged.person shouldBe owner.person.id.value
        logged.connection shouldBe agent.connection.id.value
    }

    @Test
    fun `publishing a published wine at its version changes nothing`() {
        // given
        val (account, _, agent) = aSeller()
        val record = wines.aPublishedWine(account)

        // when
        val result =
            callTool("cellar_publish_wine", publish(record.listing.id.value), agent.access.value)

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer["status"] shouldBe "PUBLISHED"
        answer["version"] shouldBe 0
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @Test
        fun `a repeat of a publishing that landed is stale, changing nothing`() {
            // given
            val (account, _, agent) = aSeller()
            val id = aCompleteDraft(account)
            callTool("cellar_publish_wine", publish(id), agent.access.value)
                .shouldBeInstanceOf<ToolResult.Answered>()

            // when
            val repeat = callTool("cellar_publish_wine", publish(id), agent.access.value)

            // then
            val problem = repeat.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 409
            problem["code"] shouldBe "conflict.stale"
            val kept = wines.load(account, ListingId(id)).shouldNotBeNull()
            kept.version shouldBe 1
            kept.status shouldBe WineStatus.PUBLISHED
        }

        @Test
        fun `an incomplete draft, naming what's missing`() {
            // given
            val (account, _, agent) = aSeller()
            val record = wines.aWine(account, WineFacts(producer = Producer.of("Luis Pato")))

            // when
            val result =
                callTool(
                    "cellar_publish_wine",
                    publish(record.listing.id.value),
                    agent.access.value,
                )

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 422
            problem["code"] shouldBe "cellar.wine.incomplete"
            problem["params"] shouldBe mapOf("missing" to listOf("alcohol", "name", "offers"))
        }

        @Test
        fun `a wine the account doesn't have is not found`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool("cellar_publish_wine", publish(UUID.randomUUID()), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 404
            problem["code"] shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `no version, as a malformed field`() {
            // given
            val (account, _, agent) = aSeller()
            val id = aCompleteDraft(account)

            // when
            val result =
                callTool("cellar_publish_wine", publish(id) - "version", agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.malformed"
            (problem["errors"] as List<*>).map { (it as Map<*, *>)["field"] } shouldBe
                listOf("version")
        }
    }

    @Test
    fun `with Cellar off, a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val result = callTool("cellar_publish_wine", publish(UUID.randomUUID()), agent.access.value)

        // then
        result.shouldBeInstanceOf<ToolResult.Refused>().problem["code"] shouldBe "product.off"
    }

    private fun aSeller(): Triple<AccountId, TestPerson, TestAgent> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        val owner = people.anOwner(account)
        return Triple(account, owner, agents.aConnection(account, owner))
    }

    private fun aCompleteDraft(account: AccountId): UUID =
        wines
            .aWine(
                account,
                WineFacts(producer = Producer.of("Luis Pato"), alcohol = Alcohol.of(135)),
                name = wines.aText(PT to "Vinhas Velhas"),
                offers = listOf(wines.anOffer()),
            ).listing.id.value

    private fun publish(wineId: UUID): Map<String, Any?> = mapOf("wineId" to wineId, "version" to 0)

    private fun endpointsAnswer(
        person: TestPerson,
        account: AccountId,
        wine: UUID,
    ): Map<String, Any?> =
        client
            .get()
            .uri("/accounts/{accountId}/cellar/wines/{wineId}", account.value, wine)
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

    private companion object {
        const val DESCRIPTION =
            "Publish a draft wine of the account's catalogue, by its `wineId`, with the " +
                "`version` cellar_get_wine answered, so buyers see it on the seller's shared " +
                "link. A wine missing what publishing needs is refused as " +
                "`cellar.wine.incomplete`, naming what's `missing`. Publishing a published " +
                "wine changes nothing. A stale version is refused as `conflict.stale`: the wine " +
                "changed since you read it, perhaps by this very call, so read it again before " +
                "publishing it again. Photos and technical sheets are added in Console."
    }
}
