package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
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

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class ChangeWineToolTest(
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
        toolsOf(listed).single { it["name"] == "cellar_change_wine" } shouldBe
            mapOf(
                "name" to "cellar_change_wine",
                "title" to "Change a wine",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_change_wine", "input"),
                "outputSchema" to committed("cellar_change_wine", "output"),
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
    fun `changes the wine at the version it read, answering what the endpoint answers`() {
        // given
        val (account, owner, agent) = aSeller()
        val id =
            wines
                .aWine(account)
                .listing.id.value

        // when
        val result = callTool("cellar_change_wine", change(id), agent.access.value)

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer shouldBe endpointsAnswer(owner, account, id)
        answer["producer"] shouldBe "Luis Pato"
        answer["name"] shouldBe mapOf("pt" to "Vinhas Velhas", "en" to "Old Vines")
        answer["version"] shouldBe 1
    }

    @Test
    fun `logs the change as the agent's person, through its connection`() {
        // given
        val (account, owner, agent) = aSeller()
        val id =
            wines
                .aWine(account)
                .listing.id.value

        // when
        callTool("cellar_change_wine", change(id), agent.access.value)
            .shouldBeInstanceOf<ToolResult.Answered>()

        // then
        val logged =
            commands
                .ids(account)
                .mapNotNull { commands.logged(account, CommandId(it)) }
                .single { it.actorKind == "agent" }
        logged.name shouldBe "cellar:wines:change"
        logged.person shouldBe owner.person.id.value
        logged.connection shouldBe agent.connection.id.value
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @Test
        fun `a repeat of a change that landed is stale, changing nothing`() {
            // given
            val (account, _, agent) = aSeller()
            val record = wines.aWine(account)
            val id = record.listing.id.value
            callTool("cellar_change_wine", change(id), agent.access.value)
                .shouldBeInstanceOf<ToolResult.Answered>()

            // when
            val repeat =
                callTool(
                    "cellar_change_wine",
                    change(id, "producer" to "Quinta das Bágeiras"),
                    agent.access.value,
                )

            // then
            val problem = repeat.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 409
            problem["code"] shouldBe "conflict.stale"
            val kept = wines.load(account, record.listing.id).shouldNotBeNull()
            kept.version shouldBe 1
            kept.facts.producer shouldBe Producer.of("Luis Pato")
        }

        @Test
        fun `a change making the wine another's twin is a duplicate, naming that wine`() {
            // given
            val (account, _, agent) = aSeller()
            val luisPato = WineFacts(producer = Producer.of("Luis Pato"))
            val other = wines.aWine(account, luisPato, wines.aText(PT to "Vinhas Velhas"))
            val id =
                wines
                    .aWine(account, luisPato, wines.aText(PT to "Baga Natural"))
                    .listing.id.value

            // when
            val result = callTool("cellar_change_wine", change(id), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 422
            problem["code"] shouldBe "cellar.wine.duplicate"
            problem["params"] shouldBe
                mapOf(
                    "wine" to
                        other.listing.id.value
                            .toString(),
                )
        }

        @Test
        fun `a wine the account doesn't have is not found`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool("cellar_change_wine", change(UUID.randomUUID()), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["status"] shouldBe 404
            problem["code"] shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `a producer over 120 characters, on its field under wine`() {
            // given
            val (account, _, agent) = aSeller()
            val id =
                wines
                    .aWine(account)
                    .listing.id.value

            // when
            val result =
                callTool(
                    "cellar_change_wine",
                    change(id, "producer" to "a".repeat(121)),
                    agent.access.value,
                )

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.invalid"
            problem["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "wine.producer",
                        "code" to "cellar.producer.too_long",
                        "params" to mapOf("max" to 120),
                    ),
                )
        }

        @Test
        fun `two offers of the same size and units, on offers under wine`() {
            // given
            val (account, _, agent) = aSeller()
            val id =
                wines
                    .aWine(account)
                    .listing.id.value
            val again = OFFER + ("price" to mapOf("cents" to 900, "currency" to "EUR"))

            // when
            val result =
                callTool(
                    "cellar_change_wine",
                    change(id, "offers" to listOf(OFFER, again)),
                    agent.access.value,
                )

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.invalid"
            (problem["errors"] as List<*>).map { (it as Map<*, *>)["field"] to it["code"] } shouldBe
                listOf("wine.offers" to "listing.offer.duplicate")
        }

        @Test
        fun `no version, as a malformed field under wine`() {
            // given
            val (account, _, agent) = aSeller()
            val id =
                wines
                    .aWine(account)
                    .listing.id.value
            val arguments = change(id)
            val wine = (arguments["wine"] as Map<*, *>) - "version"

            // when
            val result =
                callTool("cellar_change_wine", arguments + ("wine" to wine), agent.access.value)

            // then
            val problem = result.shouldBeInstanceOf<ToolResult.Refused>().problem
            problem["code"] shouldBe "request.malformed"
            (problem["errors"] as List<*>).map { (it as Map<*, *>)["field"] } shouldBe
                listOf("wine.version")
        }
    }

    @Test
    fun `with Cellar off, a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val result = callTool("cellar_change_wine", change(UUID.randomUUID()), agent.access.value)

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

    private fun change(
        wineId: UUID,
        vararg fields: Pair<String, Any?>,
    ): Map<String, Any?> =
        mapOf(
            "wineId" to wineId,
            "wine" to
                mapOf(
                    "version" to 0,
                    "producer" to "Luis Pato",
                    "region" to "Bairrada",
                    "grapes" to listOf("Baga"),
                    "alcohol" to 135,
                    "name" to mapOf("pt" to "Vinhas Velhas", "en" to "Old Vines"),
                    "offers" to listOf(OFFER),
                ) + fields,
        )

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
        val OFFER =
            mapOf(
                "volumeMl" to 750,
                "units" to 1,
                "price" to mapOf("cents" to 1250, "currency" to "EUR"),
            )

        const val DESCRIPTION =
            "Change a wine of the account's catalogue, by its `wineId`. Send the whole wine " +
                "under `wine`, with the `version` cellar_get_wine answered: an optional field " +
                "left out or empty is cleared. Offers are told apart by `volumeMl` and `units`: " +
                "an offer sent with the size and units of one the wine has keeps it, at the " +
                "price sent, and one left out is removed. An offer given another size or units " +
                "is a new one, so buyers' carts drop the old. A stale version is refused as " +
                "`conflict.stale`: the wine changed since you read it, perhaps by this very " +
                "change, so read it again before changing it again. A change that makes it the " +
                "same as another of the catalogue's wines is refused as " +
                "`cellar.wine.duplicate`, naming that wine in `wine`. A change that would leave " +
                "a published wine incomplete is refused as `cellar.wine.incomplete`, naming " +
                "what's `missing`. Photos and technical sheets are changed in Console. A wine " +
                "is added as a draft, which only the seller sees, and is published apart; " +
                "`missing` names what a draft still needs before it can be published. `name` and " +
                "`notes` hold one text per language. Only the " +
                "account's languages, which account_get_account answers, are shown and may be " +
                "written; a text in a language the account has since removed is still answered, " +
                "but hidden from buyers and in Console. `alcohol` is in tenths of a percent " +
                "(135 is 13.5%), and an offer's price is in whole cents with its currency, VAT " +
                "included."
    }
}
