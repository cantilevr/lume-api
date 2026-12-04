package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class)
class TurnProductWebTest(
    client: RestTestClient,
    private val accounts: AccountApi,
    private val builder: AccountBuilder,
) : WebTest(client) {
    @Nested
    inner class On {
        @Test
        fun `answers 204, and again when it's already on`() {
            // given
            val account = builder.anAccount()

            // when
            val first = turn(HttpMethod.PUT, account.id.value, "cellar")
            val again = turn(HttpMethod.PUT, account.id.value, "cellar")

            // then
            first.expectStatus().isNoContent
            again.expectStatus().isNoContent
            accounts.get(account.id).products shouldBe setOf(Module.CELLAR)
        }
    }

    @Nested
    inner class Off {
        @Test
        fun `answers 204, and again when it's already off`() {
            // given
            val account = builder.anAccount(products = setOf(Module.CELLAR, Module.MENU))

            // when
            val first = turn(HttpMethod.DELETE, account.id.value, "cellar")
            val again = turn(HttpMethod.DELETE, account.id.value, "cellar")

            // then
            first.expectStatus().isNoContent
            again.expectStatus().isNoContent
            accounts.get(account.id).products shouldBe setOf(Module.MENU)
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an account that doesn't exist is not found`() {
            // when
            val on = turn(HttpMethod.PUT, UUID.randomUUID(), "cellar")
            val off = turn(HttpMethod.DELETE, UUID.randomUUID(), "cellar")

            // then
            on.refusedWith(404, "account.account.not_found")
            off.refusedWith(404, "account.account.not_found")
        }

        @Test
        fun `a key that's no product's is invalid, naming the key sent`() {
            // given
            val account = builder.anAccount()

            // when
            val unknown = turn(HttpMethod.PUT, account.id.value, "billing")
            val base = turn(HttpMethod.DELETE, account.id.value, "identity")

            // then
            unknown.refusedAsInvalid("billing")
            base.refusedAsInvalid("identity")
        }

        @Test
        fun `a blank key is required`() {
            // given
            val account = builder.anAccount()

            // when
            val response = turn(HttpMethod.PUT, account.id.value, " ")

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[0].field")
                .isEqualTo("product")
                .jsonPath("$.errors[0].code")
                .isEqualTo("account.product.required")
        }

        @Test
        fun `is refused without the admin key`() {
            // given
            val account = builder.anAccount()

            // when
            val response = turn(HttpMethod.PUT, account.id.value, "cellar", key = null)

            // then
            response.expectStatus().isUnauthorized
            accounts.get(account.id).products shouldBe emptySet()
        }
    }

    private fun turn(
        method: HttpMethod,
        account: UUID,
        product: String,
        key: String? = AdminKey.VALUE,
    ): RestTestClient.ResponseSpec =
        client
            .method(method)
            .uri("/admin/accounts/{accountId}/products/{product}", account, product)
            .headers { headers ->
                headers.set(IDEMPOTENCY_KEY, CommandId.new(Clock.systemUTC()).value.toString())
                key?.let { headers.set(AdminKey.HEADER, it) }
            }.exchange()

    private fun RestTestClient.ResponseSpec.refusedWith(
        status: Int,
        code: String,
    ) {
        expectStatus()
            .isEqualTo(status)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo(code)
    }

    private fun RestTestClient.ResponseSpec.refusedAsInvalid(product: String) {
        expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo("product")
            .jsonPath("$.errors[0].code")
            .isEqualTo("account.product.invalid")
            .jsonPath("$.errors[0].params.product")
            .isEqualTo(product)
    }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}
