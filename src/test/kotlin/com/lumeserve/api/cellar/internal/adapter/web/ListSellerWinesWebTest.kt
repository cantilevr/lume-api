package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(AccountFixtures::class, CellarFixtures::class)
class ListSellerWinesWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `Without a session` {
        @Test
        fun `answers 200 with a page of wines in the language asked, saying it`() {
            // given
            val (account, address) = aSeller()
            val first =
                wines.aPublishedWine(
                    account,
                    facts("Alvaro Castro"),
                    name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                    offers = listOf(wines.anOffer().copy(label = wines.aText(EN to "Case"))),
                )
            wines.aPublishedWine(account, facts("Luis Pato"))

            // when
            val response = list(address, "en-GB,en;q=0.9,pt;q=0.8", "limit" to 1)

            // then
            response
                .expectStatus()
                .isOk
                .expectHeader()
                .valueEquals(HttpHeaders.CONTENT_LANGUAGE, "en")
                .expectHeader()
                .values(HttpHeaders.VARY) { it shouldContain HttpHeaders.ACCEPT_LANGUAGE }
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(
                    first.listing.id.value
                        .toString(),
                ).jsonPath("$.items[0].producer")
                .isEqualTo("Alvaro Castro")
                .jsonPath("$.items[0].name")
                .isEqualTo("Old Vines")
                .jsonPath("$.items[0].region")
                .isEqualTo("Bairrada")
                .jsonPath("$.items[0].grapes")
                .isEqualTo(listOf("Baga"))
                .jsonPath("$.items[0].alcohol")
                .isEqualTo(135)
                .jsonPath("$.items[0].offers[0].label")
                .isEqualTo("Case")
                .jsonPath("$.items[0].offers[0].volumeMl")
                .isEqualTo(750)
                .jsonPath("$.items[0].offers[0].price.cents")
                .isEqualTo(1250)
                .jsonPath("$.next")
                .isNotEmpty
                .jsonPath("$.total")
                .isEqualTo(null)
        }

        @Test
        fun `answers only the wines the producer, region and grape match, each trimmed`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Niepoort", "Douro"))
            wines.aPublishedWine(account, facts("Luis Pato"))

            // when
            val response =
                list(
                    address,
                    null,
                    "producer" to " NIEPOORT",
                    "region" to " dóuro ",
                    "grape" to "baga ",
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].producer")
                .isEqualTo("Niepoort")
        }

        @Test
        fun `answers the wines asked by id, ignoring after and limit, with no next page`() {
            // given
            val (account, address) = aSeller()
            val pato = wines.aPublishedWine(account, facts("Luis Pato")).wine.listing
            val castro = wines.aPublishedWine(account, facts("Alvaro Castro")).wine.listing
            wines.aPublishedWine(account, facts("Niepoort"))

            // when
            val response =
                list(
                    address,
                    null,
                    "ids" to pato.value,
                    "ids" to castro.value,
                    "limit" to 999,
                    "after" to "garbage",
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items[*].id")
                .isEqualTo(listOf(castro.value.toString(), pato.value.toString()))
                .jsonPath("$.next")
                .isEqualTo(null)
        }

        @Test
        fun `reads a single value's ids split on commas`() {
            // given
            val (account, address) = aSeller()
            val pato = wines.aPublishedWine(account, facts("Luis Pato")).wine.listing
            val castro = wines.aPublishedWine(account, facts("Alvaro Castro")).wine.listing
            wines.aPublishedWine(account, facts("Niepoort"))

            // when
            val response = list(address, null, "ids" to "${pato.value},${castro.value}")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items[*].id")
                .isEqualTo(listOf(castro.value.toString(), pato.value.toString()))
        }

        @Test
        fun `answers no wine for ids with no value`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Luis Pato"))

            // when
            val response = list(address, null, "ids" to "")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(0)
                .jsonPath("$.next")
                .isEqualTo(null)
        }

        @Test
        fun `ignores a status, answering only published wines`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Luis Pato"))
            wines.aWine(account, facts("A Draft Producer"))

            // when
            val response = list(address, null, "status" to "DRAFT")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].producer")
                .isEqualTo("Luis Pato")
        }

        @Test
        fun `answers in the seller's main language without Accept-Language`() {
            // given
            val (_, address) = aSeller()

            // when
            val response = list(address, null)

            // then
            response
                .expectStatus()
                .isOk
                .expectHeader()
                .valueEquals(HttpHeaders.CONTENT_LANGUAGE, "pt")
                .expectHeader()
                .values(HttpHeaders.VARY) { it shouldContain HttpHeaders.ACCEPT_LANGUAGE }
        }

        @Test
        fun `answers in the seller's main language for an Accept-Language it can't read`() {
            // given
            val (_, address) = aSeller()

            // when
            val response = list(address, "en;q=abc")

            // then
            response
                .expectStatus()
                .isOk
                .expectHeader()
                .valueEquals(HttpHeaders.CONTENT_LANGUAGE, "pt")
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an address no seller has is 404 seller not found`() {
            // when
            val response = list(anAddress(), null)

            // then
            response
                .expectStatus()
                .isNotFound
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.seller.not_found")
        }

        @Test
        fun `a limit over 200 is invalid on limit`() {
            // given
            val (_, address) = aSeller()

            // when
            val response = list(address, null, "limit" to 201)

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
        fun `more than 50 ids is invalid on ids`() {
            // given
            val (_, address) = aSeller()
            val ids = List(51) { "ids" to UUID.randomUUID() }

            // when
            val response = list(address, null, *ids.toTypedArray())

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.invalid")
                .jsonPath("$.errors[0].field")
                .isEqualTo("ids")
                .jsonPath("$.errors[0].code")
                .isEqualTo("cellar.ids.too_many")
                .jsonPath("$.errors[0].params.max")
                .isEqualTo(50)
        }

        @Test
        fun `an id that isn't a UUID is malformed on its place among the ids`() {
            // given
            val (_, address) = aSeller()

            // when
            val response =
                list(address, null, "ids" to UUID.randomUUID(), "ids" to "not-an-id")

            // then
            response.shouldBeMalformedOn("ids[1]")
        }

        @Test
        fun `a limit that isn't a number is malformed on limit, even with ids`() {
            // given
            val (_, address) = aSeller()

            // when
            val response = list(address, null, "ids" to UUID.randomUUID(), "limit" to "many")

            // then
            response.shouldBeMalformedOn("limit")
        }

        @Test
        fun `a cursor that can't be read is invalid on after`() {
            // given
            val (_, address) = aSeller()

            // when
            val response = list(address, null, "after" to "not-a-cursor")

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[0].field")
                .isEqualTo("after")
                .jsonPath("$.errors[0].code")
                .isEqualTo("paging.cursor.invalid")
        }
    }

    private fun RestTestClient.ResponseSpec.shouldBeMalformedOn(field: String) {
        expectStatus()
            .isBadRequest
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.malformed")
            .jsonPath("$.errors.length()")
            .isEqualTo(1)
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo("request.field.malformed")
    }

    private fun aSeller(): Pair<AccountId, String> {
        val address = anAddress()
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    address = PublicAddress.of(address),
                    languages = Languages.of(listOf(PT, EN)),
                ).id
        return account to address
    }

    private fun anAddress(): String = "casa-${UUID.randomUUID().toString().take(8)}"

    private fun facts(
        producer: String,
        region: String = "Bairrada",
    ): WineFacts =
        WineFacts(
            Producer.of(producer),
            Region.of(region),
            wines.grapes("Baga"),
            alcohol = Alcohol.of(135),
        )

    private fun list(
        address: String,
        acceptLanguage: String?,
        vararg params: Pair<String, Any>,
    ): RestTestClient.ResponseSpec =
        client
            .get()
            .uri { builder ->
                params
                    .fold(builder.path("/cellar/sellers/{address}/wines")) { uri, (name, value) ->
                        uri.queryParam(name, value)
                    }.build(address)
            }.headers { headers ->
                acceptLanguage?.let { headers.set(HttpHeaders.ACCEPT_LANGUAGE, it) }
            }.exchange()
}
