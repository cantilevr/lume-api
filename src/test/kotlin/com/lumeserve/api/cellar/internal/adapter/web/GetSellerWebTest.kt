package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(AccountFixtures::class, CellarFixtures::class)
class GetSellerWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `Without a session` {
        @Test
        fun `answers 200 with the seller`() {
            // given
            val address = anAddress()
            val account =
                accounts
                    .anAccount(
                        name = AccountName.of("Garrafeira Nacional"),
                        products = setOf(Module.CELLAR),
                        address = PublicAddress.of(address),
                        languages = Languages.of(listOf(PT, EN)),
                    ).id
            wines.aPublishedWine(account)

            // when
            val response = get(address)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.name")
                .isEqualTo("Garrafeira Nacional")
                .jsonPath("$.logoUrl")
                .isEqualTo(null)
                .jsonPath("$.whatsapp")
                .isEqualTo(null)
                .jsonPath("$.languages")
                .isEqualTo(listOf("pt", "en"))
                .jsonPath("$.filters.producers")
                .isEqualTo(listOf("Luis Pato"))
                .jsonPath("$.filters.regions")
                .isEqualTo(listOf("Bairrada"))
                .jsonPath("$.filters.grapes")
                .isEqualTo(listOf("Baga"))
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an address no seller has is 404 seller not found`() {
            // when
            val response = get(anAddress())

            // then
            response
                .expectStatus()
                .isNotFound
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.seller.not_found")
        }
    }

    private fun anAddress(): String = "casa-${UUID.randomUUID().toString().take(8)}"

    private fun get(address: String): RestTestClient.ResponseSpec =
        client
            .get()
            .uri("/cellar/sellers/{address}", address)
            .exchange()
}
