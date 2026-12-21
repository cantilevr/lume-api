package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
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
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class AddWineToolTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val signedIn: SessionBuilder,
    private val commands: CommandRows,
) : McpTest(client) {
    @Test
    fun `lists the tool neither read-only nor idempotent, with its schemas and description`() {
        // given
        val (_, _, agent) = aSeller()

        // when
        val listed = listTools(agent.access.value)

        // then
        toolsOf(listed).single { it["name"] == "cellar_add_wine" } shouldBe
            mapOf(
                "name" to "cellar_add_wine",
                "title" to "Add a wine",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_add_wine", "input"),
                "outputSchema" to committed("cellar_add_wine", "output"),
                "annotations" to
                    mapOf(
                        "readOnlyHint" to false,
                        "destructiveHint" to false,
                        "idempotentHint" to false,
                        "openWorldHint" to false,
                    ),
            )
    }

    @Test
    fun `adds a draft, answering what the endpoint answers for it`() {
        // given
        val (account, owner, agent) = aSeller()

        // when
        val result = callTool("cellar_add_wine", A_WINE, agent.access.value)

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer shouldBe endpointsAnswer(owner, account, answer["id"] as String)
        answer["status"] shouldBe "DRAFT"
        answer["name"] shouldBe mapOf("pt" to "Vinhas Velhas", "en" to "Old Vines")
        answer["alcohol"] shouldBe 135
        answer["version"] shouldBe 0
    }

    @Test
    fun `logs the add as the agent's person, through its connection`() {
        // given
        val (account, owner, agent) = aSeller()

        // when
        callTool("cellar_add_wine", A_WINE, agent.access.value)
            .shouldBeInstanceOf<ToolResult.Answered>()

        // then
        val logged =
            commands
                .ids(account)
                .mapNotNull { commands.logged(account, CommandId(it)) }
                .single { it.actorKind == "agent" }
        logged.name shouldBe "cellar:wines:add"
        logged.person shouldBe owner.person.id.value
        logged.connection shouldBe agent.connection.id.value
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @Test
        fun `a repeat of an add that landed is a duplicate, naming the wine already there`() {
            // given
            val (_, _, agent) = aSeller()
            val first =
                callTool("cellar_add_wine", A_WINE, agent.access.value)
                    .shouldBeInstanceOf<ToolResult.Answered>()
                    .structured

            // when
            val repeat = callTool("cellar_add_wine", A_WINE, agent.access.value)

            // then
            val problem = repeat.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 422
            problem["code"] shouldBe "cellar.wine.duplicate"
            problem["params"] shouldBe mapOf("wine" to first["id"])
        }

        @Test
        fun `a producer over 120 characters, on its field`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool(
                    "cellar_add_wine",
                    A_WINE + ("producer" to "a".repeat(121)),
                    agent.access.value,
                )

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.invalid"
            problem["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "producer",
                        "code" to "cellar.producer.too_long",
                        "params" to mapOf("max" to 120),
                    ),
                )
        }

        @Test
        fun `a vintage that isn't a number, as a malformed field`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool("cellar_add_wine", A_WINE + ("vintage" to "old"), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.malformed"
            (problem["errors"] as List<*>).map { (it as Map<*, *>)["field"] } shouldBe
                listOf("vintage")
        }
    }

    @Test
    fun `with Cellar off, a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val result = callTool("cellar_add_wine", A_WINE, agent.access.value)

        // then
        result.shouldBeInstanceOf<ToolResult.Refused>().problem["code"] shouldBe "product.off"
    }

    private fun aSeller(): Triple<AccountId, TestPerson, TestAgent> {
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    languages = Languages.of(listOf(PT, EN)),
                ).id
        val owner = people.anOwner(account)
        return Triple(account, owner, agents.aConnection(account, owner))
    }

    private fun endpointsAnswer(
        person: TestPerson,
        account: AccountId,
        wine: String,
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
        val A_WINE =
            mapOf(
                "producer" to "Luis Pato",
                "region" to "Bairrada",
                "grapes" to listOf("Baga"),
                "vintage" to 2019,
                "alcohol" to 135,
                "name" to mapOf("pt" to "Vinhas Velhas", "en" to "Old Vines"),
                "offers" to
                    listOf(
                        mapOf(
                            "volumeMl" to 750,
                            "units" to 1,
                            "price" to mapOf("cents" to 1250, "currency" to "EUR"),
                        ),
                    ),
            )

        const val DESCRIPTION =
            "Add a wine to the account's catalogue, as a draft; anything left out is listed in " +
                "`missing` until it's filled in. A wine the catalogue already has, the same " +
                "producer, vintage and a name alike, is refused as `cellar.wine.duplicate`, " +
                "naming it in `wine`: it's already there, so don't add it again. After a call " +
                "that failed or timed out, look for the wine with cellar_list_wines before " +
                "adding it again. Photos and technical sheets are added in Console. A wine is " +
                "added as a draft, which only the seller sees, and is published apart; " +
                "`missing` names what a draft still needs before it can be published. `name`, " +
                "`notes` and each offer's `label` hold one text per language. Only the " +
                "account's languages, which account_get_account answers, are shown and may be " +
                "written; a text in a language the account has since removed is still answered, " +
                "but hidden from buyers and in Console. `alcohol` is in tenths of a percent " +
                "(135 is 13.5%), and an offer's price is in whole cents with its currency, VAT " +
                "included."
    }
}
