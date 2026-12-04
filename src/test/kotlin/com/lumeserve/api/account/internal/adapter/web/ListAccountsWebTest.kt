package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class ListAccountsWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
) : WebTest(client) {
    @Nested
    inner class Listed {
        @Test
        fun `answers 200 with a page of accounts, each with its owners, products and opening`() {
            // given
            val name = "Lista ${UUID.randomUUID()}"
            val account =
                accounts.anAccount(
                    name = AccountName.of(name),
                    products = setOf(Module.MENU, Module.CELLAR),
                )
            val owner = people.anOwner(account.id)

            // when
            val response = list("limit" to 1, "after" to before(name).value)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(account.id.value.toString())
                .jsonPath("$.items[0].name")
                .isEqualTo(name)
                .jsonPath("$.items[0].owners")
                .isEqualTo(listOf(owner.person.email.value))
                .jsonPath("$.items[0].products")
                .isEqualTo(listOf("cellar", "menu"))
                .jsonPath("$.items[0].openedAt")
                .isEqualTo(account.openedAt.toString())
                .jsonPath("$.total")
                .isEmpty
        }

        @Test
        fun `answers the total when asked`() {
            // given
            accounts.anAccount()

            // when
            val response = list("limit" to 1, "count" to true)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.total")
                .isNumber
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
                .jsonPath("$.code")
                .isEqualTo("request.invalid")
                .jsonPath("$.errors[0].field")
                .isEqualTo("limit")
                .jsonPath("$.errors[0].code")
                .isEqualTo("paging.limit.invalid")
        }

        @Test
        fun `a damaged cursor is invalid on after`() {
            // when
            val response = list("after" to "damaged")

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

        @Test
        fun `is refused without the admin key`() {
            // when
            val response = list(key = null)

            // then
            response.expectStatus().isUnauthorized
        }
    }

    private fun list(
        vararg params: Pair<String, Any>,
        key: String? = AdminKey.VALUE,
    ): RestTestClient.ResponseSpec =
        client
            .get()
            .uri { builder ->
                params
                    .fold(builder.path("/admin/accounts")) { uri, (name, value) ->
                        uri.queryParam(name, value)
                    }.build()
            }.headers { headers -> key?.let { headers.set(AdminKey.HEADER, it) } }
            .exchange()

    private fun before(name: String) = Cursor.encode("name", emptyMap(), listOf(name), UUID(0, 0))
}
