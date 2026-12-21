package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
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
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.testing.McpTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class ListWinesToolTest(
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
        toolsOf(listed).single { it["name"] == "cellar_list_wines" } shouldBe
            mapOf(
                "name" to "cellar_list_wines",
                "title" to "List the wines",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_list_wines", "input"),
                "outputSchema" to committed("cellar_list_wines", "output"),
                "annotations" to READ_ONLY,
            )
    }

    @Nested
    inner class `It answers what the endpoint answers` {
        @Test
        fun `every wine, whole, when the filters are left out`() {
            // given
            val (account, owner, agent) = aSeller()
            wines.aPublishedWine(
                account,
                name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                notes = wines.aText(PT to "Fresco"),
            )
            wines.aWine(account, WineFacts(producer = Producer.of("Niepoort")))

            // when
            val result = callTool("cellar_list_wines", emptyMap(), agent.access.value)

            // then
            val answer = answered(result)
            answer shouldBe endpointsAnswer(owner, account)
            (answer["items"] as List<*>).size shouldBe 2
        }

        @Test
        fun `the filters, a page and its total, then the next page from its cursor`() {
            // given
            val (account, owner, agent) = aSeller()
            val douro = WineFacts(region = Region.of("Douro"), alcohol = Alcohol.of(135))
            wines.aWine(account, douro.copy(producer = Producer.of("Niepoort")))
            wines.aWine(account, douro.copy(producer = Producer.of("Quinta do Crasto")))
            wines.aWine(account, douro.copy(producer = Producer.of("Vale Meão")))
            wines.aWine(account, douro, status = WineStatus.PUBLISHED)
            wines.aWine(account, WineFacts(region = Region.of("Bairrada")))
            val filters = mapOf("status" to "DRAFT", "region" to " dóuro ")

            // when
            val first =
                answered(
                    callTool(
                        "cellar_list_wines",
                        mapOf("filters" to filters, "limit" to 2, "count" to true),
                        agent.access.value,
                    ),
                )
            val next = first["next"].shouldNotBeNull() as String
            val second =
                answered(
                    callTool(
                        "cellar_list_wines",
                        mapOf("filters" to filters, "after" to next, "limit" to 2),
                        agent.access.value,
                    ),
                )

            // then
            first shouldBe
                endpointsAnswer(
                    owner,
                    account,
                    "status" to "DRAFT",
                    "region" to " dóuro ",
                    "limit" to 2,
                    "count" to true,
                )
            first["total"] shouldBe 3
            second shouldBe
                endpointsAnswer(
                    owner,
                    account,
                    "status" to "DRAFT",
                    "region" to " dóuro ",
                    "after" to next,
                    "limit" to 2,
                )
            producersOf(first) + producersOf(second) shouldBe
                listOf("Niepoort", "Quinta do Crasto", "Vale Meão")
        }
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @Test
        fun `a status not DRAFT or PUBLISHED is malformed on it`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool(
                    "cellar_list_wines",
                    mapOf("filters" to mapOf("status" to "drafts")),
                    agent.access.value,
                )

            // then
            val problem = refused(result)
            problem["status"] shouldBe 400
            problem["code"] shouldBe "request.malformed"
            fieldsOf(problem) shouldBe listOf("filters.status" to "request.field.malformed")
        }

        @Test
        fun `a limit out of its range is invalid on limit`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result = callTool("cellar_list_wines", mapOf("limit" to 0), agent.access.value)

            // then
            val problem = refused(result)
            problem["status"] shouldBe 422
            problem["code"] shouldBe "request.invalid"
            fieldsOf(problem) shouldBe listOf("limit" to "paging.limit.invalid")
        }

        @Test
        fun `a cursor from other filters is invalid on after`() {
            // given
            val (account, _, agent) = aSeller()
            wines.aWine(account, WineFacts(region = Region.of("Douro")))
            wines.aWine(account, WineFacts(region = Region.of("Douro")))
            val next =
                answered(
                    callTool(
                        "cellar_list_wines",
                        mapOf("filters" to mapOf("region" to "Douro"), "limit" to 1),
                        agent.access.value,
                    ),
                )["next"]

            // when
            val result =
                callTool(
                    "cellar_list_wines",
                    mapOf("filters" to mapOf("region" to "Dão"), "after" to next),
                    agent.access.value,
                )

            // then
            val problem = refused(result)
            problem["status"] shouldBe 422
            fieldsOf(problem) shouldBe listOf("after" to "paging.cursor.invalid")
        }
    }

    @Test
    fun `with Cellar off, no cellar tool is listed, and a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val listed = listTools(agent.access.value)
        val result = callTool("cellar_list_wines", emptyMap(), agent.access.value)

        // then
        toolsOf(listed).filter { (it["name"] as String).startsWith("cellar_") }.shouldBeEmpty()
        val problem = refused(result)
        problem["status"] shouldBe 403
        problem["code"] shouldBe "product.off"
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
        vararg params: Pair<String, Any>,
    ): Map<String, Any?> =
        client
            .get()
            .uri { builder ->
                params
                    .fold(
                        builder.path("/accounts/{accountId}/cellar/wines"),
                    ) { uri, (name, value) ->
                        uri.queryParam(name, value)
                    }.build(account.value)
            }.headers(signedIn.signedIn(person))
            .exchange()
            .expectStatus()
            .isOk
            .expectBody<Map<String, Any?>>()
            .returnResult()
            .responseBody
            .shouldNotBeNull()

    private fun answered(result: ToolResult) =
        result.shouldBeInstanceOf<ToolResult.Answered>().structured

    private fun refused(result: ToolResult) =
        result.shouldBeInstanceOf<ToolResult.Refused>().problem

    private fun fieldsOf(problem: Map<String, Any?>) =
        (problem["errors"] as List<*>).map { it as Map<*, *> }.map { it["field"] to it["code"] }

    private fun producersOf(page: Map<String, Any?>) =
        (page["items"] as List<*>).map { (it as Map<*, *>)["producer"] }

    private fun toolsOf(listed: Map<String, Any?>): List<Map<*, *>> =
        (listed["tools"] as List<*>).map { it as Map<*, *> }

    private companion object {
        val READ_ONLY =
            mapOf(
                "readOnlyHint" to true,
                "destructiveHint" to false,
                "idempotentHint" to false,
                "openWorldHint" to false,
            )

        const val DESCRIPTION =
            "List the wines of the account's catalogue, drafts and published, a page at a " +
                "time, sorted by producer, region and vintage. Each filter, `status`, " +
                "`producer`, `region` and `grape`, matches a whole value, case and accents " +
                "ignored; leave them out for every wine. Pass the answer's `next` as `after` " +
                "for the next page, with the same filters; `count` true adds the `total`. A " +
                "wine is added as a draft, which only the seller sees, and is published apart; " +
                "`missing` names what a draft still needs before it can be published. `name`, " +
                "`notes` and each offer's `label` hold one text per language. Only the " +
                "account's languages, which account_get_account answers, are shown and may be " +
                "written; a text in a language the account has since removed is still answered, " +
                "but hidden from buyers and in Console. `alcohol` is in tenths of a percent " +
                "(135 is 13.5%), and an offer's price is in whole cents with its currency, VAT " +
                "included."
    }
}
