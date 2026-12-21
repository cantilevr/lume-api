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
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.testing.McpTest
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
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class GetWineToolTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : McpTest(client) {
    @Test
    fun `lists the tool read-only, with its schemas and description`() {
        // given
        val (_, _, agent) = aSeller()

        // when
        val listed = listTools(agent.access.value)

        // then
        toolsOf(listed).single { it["name"] == "cellar_get_wine" } shouldBe
            mapOf(
                "name" to "cellar_get_wine",
                "title" to "Read a wine",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_get_wine", "input"),
                "outputSchema" to committed("cellar_get_wine", "output"),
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
    fun `answers what the endpoint answers`() {
        // given
        val (account, owner, agent) = aSeller()
        val wine =
            wines.aPublishedWine(
                account,
                name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                notes = wines.aText(PT to "Fresco"),
            )
        val id = wine.listing.id.value

        // when
        val result = callTool("cellar_get_wine", mapOf("wineId" to id), agent.access.value)

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer shouldBe endpointsAnswer(owner, account, id)
        answer["alcohol"] shouldBe 135
        answer["name"] shouldBe mapOf("pt" to "Vinhas Velhas", "en" to "Old Vines")
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @Test
        fun `a wine the account doesn't have is not found`() {
            // given
            val (_, _, agent) = aSeller()
            val (other, _, _) = aSeller()
            val theirs =
                wines
                    .aWine(other)
                    .listing.id.value

            // when
            val unknown =
                callTool(
                    "cellar_get_wine",
                    mapOf("wineId" to UUID.randomUUID()),
                    agent.access.value,
                )
            val another = callTool("cellar_get_wine", mapOf("wineId" to theirs), agent.access.value)

            // then
            listOf(unknown, another).forEach {
                val problem = it.shouldBeInstanceOf<ToolResult.Refused>().problem
                problem["status"] shouldBe 404
                problem["code"] shouldBe "cellar.wine.not_found"
            }
        }

        @Test
        fun `a wineId that isn't a UUID is malformed on it`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result = callTool("cellar_get_wine", mapOf("wineId" to "wine"), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.malformed"
            (problem["errors"] as List<*>).map { (it as Map<*, *>)["field"] } shouldBe
                listOf("wineId")
        }
    }

    @Test
    fun `with Cellar off, a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val result =
            callTool("cellar_get_wine", mapOf("wineId" to UUID.randomUUID()), agent.access.value)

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
            "Read one wine of the account's catalogue, a draft or published, by its `id` as " +
                "cellar_list_wines answers it, with its offers and its `version`. A wine is " +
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
