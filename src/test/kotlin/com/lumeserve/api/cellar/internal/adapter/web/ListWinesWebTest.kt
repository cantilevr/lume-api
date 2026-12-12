package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class ListWinesWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `answers 200 with a page of whole wines, the next cursor and the total`() {
            // given
            val (account, owner) = aSeller()
            val first =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Alvaro Castro")),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    offers = listOf(wines.anOffer()),
                )
            wines.aWine(account, WineFacts(producer = Producer.of("Luis Pato")))

            // when
            val response = list(owner, account, "limit" to 1, "count" to true)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(
                    first.listing.id.value
                        .toString(),
                ).jsonPath("$.items[0].producer")
                .isEqualTo("Alvaro Castro")
                .jsonPath("$.items[0].name.pt")
                .isEqualTo("Vinhas Velhas")
                .jsonPath("$.items[0].offers[0].volumeMl")
                .isEqualTo(750)
                .jsonPath("$.items[0].status")
                .isEqualTo("DRAFT")
                .jsonPath("$.items[0].missing")
                .isEqualTo(listOf("alcohol"))
                .jsonPath("$.next")
                .isNotEmpty
                .jsonPath("$.total")
                .isEqualTo(2)
        }

        @Test
        fun `answers only the wines with the status asked`() {
            // given
            val (account, owner) = aSeller()
            wines.aWine(account)
            val published = wines.aWine(account, status = WineStatus.PUBLISHED)

            // when
            val response = list(owner, account, "status" to "PUBLISHED")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(
                    published.listing.id.value
                        .toString(),
                ).jsonPath("$.next")
                .isEqualTo(null)
        }

        @Test
        fun `answers only the wines the producer, region and grape match, each trimmed`() {
            // given
            val (account, owner) = aSeller()
            val douro = WineFacts(producer = Producer.of("Niepoort"), region = Region.of("Douro"))
            val wanted = wines.aWine(account, douro.copy(grapes = wines.grapes("Touriga Nacional")))
            wines.aWine(account, douro.copy(grapes = wines.grapes("Baga")))
            wines.aWine(account, WineFacts(producer = Producer.of("Luis Pato")))

            // when
            val response =
                list(
                    owner,
                    account,
                    "producer" to " NIEPOORT",
                    "region" to " dóuro ",
                    "grape" to "touriga nacional ",
                    "count" to true,
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(
                    wanted.listing.id.value
                        .toString(),
                ).jsonPath("$.total")
                .isEqualTo(1)
        }

        @Test
        fun `takes a blank filter as left out, continuing a cursor made without it`() {
            // given
            val (account, owner) = aSeller()
            wines.aWine(account, WineFacts(producer = Producer.of("Alvaro Castro")))
            val last = wines.aWine(account, WineFacts(producer = Producer.of("Luis Pato")))
            val next =
                list(owner, account, "limit" to 1)
                    .expectBody(Map::class.java)
                    .returnResult()
                    .responseBody
                    ?.get("next")
                    .let { checkNotNull(it as String?) }

            // when
            val response =
                list(
                    owner,
                    account,
                    "after" to next,
                    "producer" to "",
                    "region" to " ",
                    "grape" to "",
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(
                    last.listing.id.value
                        .toString(),
                )
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an unknown status is malformed on status`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = list(owner, account, "status" to "draft")

            // then
            response
                .expectStatus()
                .isBadRequest
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.malformed")
                .jsonPath("$.errors[0].field")
                .isEqualTo("status")
                .jsonPath("$.errors[0].code")
                .isEqualTo("request.field.malformed")
        }

        @Test
        fun `a limit over 200 is invalid on limit`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = list(owner, account, "limit" to 201)

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[0].field")
                .isEqualTo("limit")
                .jsonPath("$.errors[0].code")
                .isEqualTo("paging.limit.invalid")
        }

        @Test
        fun `with Cellar off, 403 product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val response = list(owner, account)

            // then
            response
                .expectStatus()
                .isForbidden
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("product.off")
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun list(
        person: TestPerson,
        account: AccountId,
        vararg params: Pair<String, Any>,
    ): RestTestClient.ResponseSpec =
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
}
