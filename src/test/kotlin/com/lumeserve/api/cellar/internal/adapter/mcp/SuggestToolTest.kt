package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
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
import com.lumeserve.api.shared.Module
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class SuggestToolTest(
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
        toolsOf(listed).single { it["name"] == "cellar_suggest" } shouldBe
            mapOf(
                "name" to "cellar_suggest",
                "title" to "Suggest producers, regions and grapes",
                "description" to DESCRIPTION,
                "inputSchema" to committed("cellar_suggest", "input"),
                "outputSchema" to committed("cellar_suggest", "output"),
                "annotations" to
                    mapOf(
                        "readOnlyHint" to true,
                        "destructiveHint" to false,
                        "idempotentHint" to false,
                        "openWorldHint" to false,
                    ),
            )
    }

    @ParameterizedTest
    @CsvSource(
        "producer, quín, Quinta do Crasto",
        "region, dou, Douro",
        "grape, tour, Touriga Nacional",
    )
    fun `answers what the endpoint answers, for each field`(
        field: String,
        prefix: String,
        value: String,
    ) {
        // given
        val (account, owner, agent) = aSeller()
        wines.aWine(
            account,
            WineFacts(
                producer = Producer.of("Quinta do Crasto"),
                region = Region.of("Douro"),
                grapes = wines.grapes("Touriga Nacional"),
            ),
        )
        wines.aWine(
            account,
            WineFacts(
                producer = Producer.of("Luis Pato"),
                region = Region.of("Bairrada"),
                grapes = wines.grapes("Baga"),
            ),
        )

        // when
        val result =
            callTool(
                "cellar_suggest",
                mapOf("field" to field, "prefix" to prefix),
                agent.access.value,
            )

        // then
        val answer = result.shouldBeInstanceOf<ToolResult.Answered>().structured
        answer shouldBe endpointsAnswer(owner, account, field, prefix)
        answer shouldBe mapOf("values" to listOf(value))
    }

    @Nested
    inner class `It refuses as the endpoint does, as a tool error` {
        @ParameterizedTest
        @ValueSource(strings = ["PRODUCER", "name", ""])
        fun `a field not one of the three is malformed on field`(field: String) {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result =
                callTool(
                    "cellar_suggest",
                    mapOf("field" to field, "prefix" to "q"),
                    agent.access.value,
                )

            // then
            result.shouldBeMalformedOn("field")
        }

        @Test
        fun `a field left out is malformed on field`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result = callTool("cellar_suggest", mapOf("prefix" to "q"), agent.access.value)

            // then
            result.shouldBeMalformedOn("field")
        }

        @Test
        fun `a prefix left out is malformed on prefix`() {
            // given
            val (_, _, agent) = aSeller()

            // when
            val result = callTool("cellar_suggest", mapOf("field" to "grape"), agent.access.value)

            // then
            result.shouldBeMalformedOn("prefix")
        }
    }

    @Test
    fun `with Cellar off, a call is refused product off`() {
        // given
        val account = accounts.anAccount().id
        val agent = agents.aConnection(account, people.anOwner(account))

        // when
        val result =
            callTool(
                "cellar_suggest",
                mapOf("field" to "grape", "prefix" to "t"),
                agent.access.value,
            )

        // then
        result.shouldBeInstanceOf<ToolResult.Refused>().problem["code"] shouldBe "product.off"
    }

    private fun ToolResult.shouldBeMalformedOn(field: String) {
        val problem = shouldBeInstanceOf<ToolResult.Refused>().problem
        problem["status"] shouldBe 400
        problem["code"] shouldBe "request.malformed"
        (problem["errors"] as List<*>).map { (it as Map<*, *>)["field"] to it["code"] } shouldBe
            listOf(field to "request.field.malformed")
    }

    private fun aSeller(): Triple<AccountId, TestPerson, TestAgent> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        val owner = people.anOwner(account)
        return Triple(account, owner, agents.aConnection(account, owner))
    }

    private fun endpointsAnswer(
        person: TestPerson,
        account: AccountId,
        field: String,
        prefix: String,
    ): Map<String, Any?> =
        client
            .get()
            .uri { builder ->
                builder
                    .path("/accounts/{accountId}/cellar/suggestions")
                    .queryParam("field", field)
                    .queryParam("prefix", prefix)
                    .build(account.value)
            }.headers(signedIn.signedIn(person))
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
            "Suggest the producers, regions or grapes (`field`) the account's wines already " +
                "have, drafts and published, that start with `prefix`, case and accents ignored: " +
                "at most 10, one spelling each. Use them to write a producer, region or grape " +
                "the way the catalogue already spells it, and to filter cellar_list_wines by a " +
                "whole value. A blank prefix answers none."
    }
}
