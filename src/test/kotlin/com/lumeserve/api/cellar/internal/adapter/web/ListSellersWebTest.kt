package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(AccountFixtures::class, CellarFixtures::class)
class ListSellersWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    private val prefix = "s${UUID.randomUUID().toString().take(8)}"

    @Nested
    inner class `Without a session` {
        @Test
        fun `answers 200 with a page of addresses, and next`() {
            // given
            aSellerWithAPublishedWine("$prefix-a")
            aSellerWithAPublishedWine("$prefix-b")

            // when
            val response = list("after" to from(prefix), "limit" to 1)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items")
                .isEqualTo(listOf("$prefix-a"))
                .jsonPath("$.next")
                .isNotEmpty
                .jsonPath("$.total")
                .isEqualTo(null)
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a limit over 200 is invalid on limit`() {
            // when
            val response = list("limit" to 201)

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
        fun `a cursor that can't be read is invalid on after`() {
            // when
            val response = list("after" to "not-a-cursor")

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

    private fun aSellerWithAPublishedWine(address: String) {
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    address = PublicAddress.of(address),
                ).id
        wines.aPublishedWine(account)
    }

    /** A cursor just before [start], as if the list had reached it, so other tests' sellers stay out. */
    private fun from(start: String): String =
        Cursor.encode("address", mapOf("product" to "cellar"), listOf(start), UUID(0, 0)).value

    private fun list(vararg params: Pair<String, Any>): RestTestClient.ResponseSpec =
        client
            .get()
            .uri { builder ->
                params
                    .fold(builder.path("/cellar/sellers")) { uri, (name, value) ->
                        uri.queryParam(name, value)
                    }.build()
            }.exchange()
}
