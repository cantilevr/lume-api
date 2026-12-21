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
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.testing.McpTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class AddWinesToolTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val signedIn: SessionBuilder,
) : McpTest(client) {
    @Test
    fun `lists the tool neither read-only nor idempotent, with its schemas and description`() {
        // given
        val (_, _, agent) = aSeller()

        // when
        val listed = listTools(agent.access.value)

        // then
        (listed["tools"] as List<*>).map { it as Map<*, *> }.single {
            it["name"] == "cellar_add_wines"
        } shouldBe
            mapOf(
                "name" to "cellar_add_wines",
                "title" to "Add wines",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_add_wines", "input"),
                "outputSchema" to committed("cellar_add_wines", "output"),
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
    fun `answers one result per wine in the order sent, each added as a draft or refused alone`() {
        // given
        val (account, owner, agent) = aSeller()
        val tooLong = aWine("Quinta A", "Branco") + ("producer" to "a".repeat(121))

        // when
        val result =
            callTool(
                "cellar_add_wines",
                mapOf(
                    "wines" to
                        listOf(
                            aWine("Luis Pato", "Vinhas Velhas"),
                            tooLong,
                            aWine("Niepoort", "Redoma"),
                        ),
                ),
                agent.access.value,
            )

        // then
        val results = resultsOf(result)
        results.map { it["index"] } shouldBe listOf(0, 1, 2)
        val first = results[0]["wine"] as Map<*, *>
        first shouldBe endpointsAnswer(owner, account, first["id"] as String)
        first["status"] shouldBe "DRAFT"
        results[0]["problem"] shouldBe null
        (results[2]["wine"] as Map<*, *>)["producer"] shouldBe "Niepoort"
        results[1]["wine"] shouldBe null
        results[1]["problem"] shouldBe
            mapOf(
                "title" to "Unprocessable Content",
                "status" to 422,
                "code" to "request.invalid",
                "params" to emptyMap<String, Any?>(),
                "errors" to
                    listOf(
                        mapOf(
                            "field" to "producer",
                            "code" to "cellar.producer.too_long",
                            "params" to mapOf("max" to 120),
                        ),
                    ),
            )
    }

    @Test
    fun `refuses a wine already there, and one the same as an earlier one, as duplicates`() {
        // given
        val (_, _, agent) = aSeller()
        val there =
            resultsOf(
                callTool(
                    "cellar_add_wines",
                    mapOf("wines" to listOf(aWine("Luis Pato", "Vinhas Velhas"))),
                    agent.access.value,
                ),
            ).single()["wine"] as Map<*, *>

        // when
        val result =
            callTool(
                "cellar_add_wines",
                mapOf(
                    "wines" to
                        listOf(
                            aWine("Niepoort", "Redoma"),
                            aWine("Luis Pato", "Vinhas Velhas"),
                            aWine("Niepoort", "Redoma"),
                        ),
                ),
                agent.access.value,
            )

        // then
        val results = resultsOf(result)
        results[0]["problem"] shouldBe null
        problemOf(results[1]) shouldBe ("cellar.wine.duplicate" to mapOf("wine" to there["id"]))
        problemOf(results[2]) shouldBe ("cellar.wine.duplicate" to mapOf("index" to 0))
    }

    @Nested
    inner class `It refuses the whole call as a tool error` {
        @Test
        fun `with no wines, as wines required`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool("cellar_add_wines", mapOf("wines" to emptyList<Any>()), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.invalid"
            problem["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "wines",
                        "code" to "cellar.wines.required",
                        "params" to emptyMap<String, Any?>(),
                    ),
                )
        }

        @Test
        fun `with a wine that can't be read, as malformed on its field, adding none`() {
            // given
            val (account, owner, agent) = aSeller()
            val wines =
                listOf(
                    aWine("Luis Pato", "Vinhas Velhas"),
                    aWine("Niepoort", "Redoma") + ("vintage" to "old"),
                )

            // when
            val result = callTool("cellar_add_wines", mapOf("wines" to wines), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.malformed"
            problem["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "wines[1].vintage",
                        "code" to "request.field.malformed",
                        "params" to emptyMap<String, Any?>(),
                    ),
                )
            winesOf(owner, account) shouldHaveSize 0
        }

        @Test
        fun `with a wine that has a field the schema doesn't, as unknown on it, adding none`() {
            // given
            val (account, owner, agent) = aSeller()
            val wines =
                listOf(
                    aWine("Luis Pato", "Vinhas Velhas"),
                    aWine("Niepoort", "Redoma") + ("color" to "red"),
                )

            // when
            val result = callTool("cellar_add_wines", mapOf("wines" to wines), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.invalid"
            problem["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "wines[1].color",
                        "code" to "request.field.unknown",
                        "params" to emptyMap<String, Any?>(),
                    ),
                )
            winesOf(owner, account) shouldHaveSize 0
        }

        @Test
        fun `with over 50 wines, as too many, adding none`() {
            // given
            val (account, owner, agent) = aSeller()
            val wines = (1..51).map { aWine("Produtor $it", "Tinto") }

            // when
            val result = callTool("cellar_add_wines", mapOf("wines" to wines), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.invalid"
            problem["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "wines",
                        "code" to "cellar.wines.too_many",
                        "params" to mapOf("max" to 50),
                    ),
                )
            winesOf(owner, account) shouldHaveSize 0
        }
    }

    @Test
    fun `adds 50 wines in one call`() {
        // given
        val (_, _, agent) = aSeller()
        val wines = (1..50).map { aWine("Produtor $it", "Tinto") }

        // when
        val result = callTool("cellar_add_wines", mapOf("wines" to wines), agent.access.value)

        // then
        resultsOf(result).map { (it["wine"] as Map<*, *>)["status"] } shouldBe List(50) { "DRAFT" }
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

    private fun resultsOf(result: ToolResult): List<Map<*, *>> =
        (result.shouldBeInstanceOf<ToolResult.Answered>().structured["results"] as List<*>).map {
            it as Map<*, *>
        }

    private fun problemOf(item: Map<*, *>): Pair<Any?, Any?> {
        val problem = item["problem"] as Map<*, *>
        return problem["code"] to problem["params"]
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

    private fun winesOf(
        person: TestPerson,
        account: AccountId,
    ): List<*> =
        client
            .get()
            .uri("/accounts/{accountId}/cellar/wines", account.value)
            .headers(signedIn.signedIn(person))
            .exchange()
            .expectStatus()
            .isOk
            .expectBody<Map<String, Any?>>()
            .returnResult()
            .responseBody
            .shouldNotBeNull()["items"] as List<*>

    private companion object {
        fun aWine(
            producer: String,
            name: String,
        ) = mapOf(
            "producer" to producer,
            "region" to "Bairrada",
            "grapes" to listOf("Baga"),
            "vintage" to 2019,
            "alcohol" to 135,
            "name" to mapOf("pt" to name),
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
            "Add 1 to 50 wines to the account's catalogue in one call, each as " +
                "cellar_add_wine adds one. Each wine is checked on its own: `results` answers " +
                "one per wine, in the order sent, with its `index` and either the `wine` added " +
                "or the `problem` that refused it, so a wine refused never stops the others; " +
                "only a wine that can't be read (a required field missing, a value of the " +
                "wrong type, or a field the schema doesn't have) refuses the whole call, " +
                "adding none. A wine the catalogue already has, the same producer, vintage and " +
                "a name alike, is refused as `cellar.wine.duplicate`, naming it in `wine`: it's " +
                "already there, so don't add it again; one the same as a wine earlier in the " +
                "call is refused the same way, naming that wine's `index`. After a call that " +
                "failed or timed out, look for the wines with cellar_list_wines before adding " +
                "them again. Photos and technical sheets are added in Console. A wine is added " +
                "as a draft, which only the seller sees, and is published apart; `missing` " +
                "names what a draft still needs before it can be published. `name`, `notes` and " +
                "each offer's `label` hold one text per language. Only the account's languages, " +
                "which account_get_account answers, are shown and may be written; a text in a " +
                "language the account has since removed is still answered, but hidden from " +
                "buyers and in Console. `alcohol` is in tenths of a percent (135 is 13.5%), and " +
                "an offer's price is in whole cents with its currency, VAT included."
    }
}
