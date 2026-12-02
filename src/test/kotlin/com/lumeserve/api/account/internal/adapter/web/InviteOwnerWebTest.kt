package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.identity.testing.PersonBuilder.Companion.randomEmail
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.Email
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

class InviteOwnerWebTest(
    client: RestTestClient,
    private val identity: IdentityApi,
) : WebTest(client) {
    @Nested
    inner class Invited {
        @Test
        fun `answers 201 with the new account's id, created, and its products`() {
            // given
            val email = randomEmail()

            // when
            val response =
                invite(
                    """
                    {
                      "person": {"email": "${email.value}", "name": "Ana Ferreira", "language": "en"},
                      "account": {"name": "Casa Ferreira", "products": ["menu", "cellar"]}
                    }
                    """,
                )

            // then
            val invited =
                response
                    .expectStatus()
                    .isCreated
                    .expectBody<InvitedResponse>()
                    .returnResult()
                    .responseBody
            invited?.created shouldBe true
            invited?.products shouldBe listOf("cellar", "menu")
            invited?.account shouldBe identity.accountOwnedBy(email)?.value.toString()
        }

        @Test
        fun `resends with only the person, answering created false`() {
            // given
            val email = randomEmail()
            invite(newOwner(email)).expectStatus().isCreated

            // when
            val response = invite("""{"person": {"email": "  ${email.value.uppercase()} "}}""")

            // then
            response
                .expectStatus()
                .isCreated
                .expectBody()
                .jsonPath("$.created")
                .isEqualTo(false)
                .jsonPath("$.account")
                .isEqualTo(identity.accountOwnedBy(email)?.value.toString())
        }

        @Test
        fun `is refused without the admin key`() {
            // given
            val body = newOwner(randomEmail())

            // when
            val response = invite(body, key = null)

            // then
            response.expectStatus().isUnauthorized
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `answers every field at fault at once`() {
            // given
            val tooLong = "x".repeat(81)

            // when
            val response =
                invite(
                    """
                    {
                      "person": {"email": "not-an-address", "name": "$tooLong", "language": "fr"},
                      "account": {"name": "$tooLong", "products": ["cellar", "billing", "identity"]}
                    }
                    """,
                )

            // then
            response.refusedWith(
                "person.email" to "email.invalid",
                "person.name" to "identity.person.name.too_long",
                "person.language" to "language.invalid",
                "account.name" to "account.name.too_long",
                "account.products[1]" to "account.product.unknown",
                "account.products[2]" to "account.product.unknown",
            )
        }

        @Test
        fun `a product that isn't one names the key sent`() {
            // when
            val response = invite(newOwner(randomEmail(), products = """["billing"]"""))

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[0].params.product")
                .isEqualTo("billing")
        }

        @Test
        fun `an email over 254 characters is too long, and a blank one is required`() {
            // given
            val long = "a".repeat(250) + "@lume.pt"

            // when
            val tooLong = invite(newOwner(Email.of("x@lume.pt"), rawEmail = long))
            val blank = invite(newOwner(Email.of("x@lume.pt"), rawEmail = "  "))

            // then
            tooLong.refusedWith("person.email" to "email.too_long")
            blank.refusedWith("person.email" to "email.required")
        }

        @Test
        fun `a blank language is invalid`() {
            // when
            val response = invite(newOwner(randomEmail(), language = ""))

            // then
            response.refusedWith("person.language" to "language.invalid")
        }

        @Test
        fun `a new email with no account name is refused, and creates nothing`() {
            // given
            val email = randomEmail()

            // when
            val response =
                invite(
                    """{"person": {"email": "${email.value}", "name": "Ana"}, "account": {"name": " "}}""",
                )

            // then
            response.refusedWith("account.name" to "account.name.required")
            identity.accountOwnedBy(email).shouldBeNull()
        }

        @Test
        fun `a new person with no name is refused, and creates nothing`() {
            // given
            val email = randomEmail()

            // when
            val response =
                invite("""{"person": {"email": "${email.value}"}, "account": {"name": "Casa"}}""")

            // then
            response.refusedWith("person.name" to "identity.person.name.required")
            identity.accountOwnedBy(email).shouldBeNull()
        }

        @Test
        fun `a null product key is malformed, naming its index`() {
            // when
            val response = invite(newOwner(randomEmail(), products = """["menu", null]"""))

            // then
            response
                .expectStatus()
                .isBadRequest
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.malformed")
                .jsonPath("$.errors[0].field")
                .isEqualTo("account.products[1]")
                .jsonPath("$.errors[0].code")
                .isEqualTo("request.field.malformed")
        }

        @Test
        fun `a request without its person is malformed`() {
            // when
            val response = invite("""{"account": {"name": "Casa"}}""")

            // then
            response
                .expectStatus()
                .isBadRequest
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.malformed")
        }
    }

    private fun invite(
        body: String,
        key: String? = AdminKey.VALUE,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri(PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .headers { headers -> key?.let { headers.set(AdminKey.HEADER, it) } }
            .body(body.trimIndent())
            .exchange()

    private fun newOwner(
        email: Email,
        rawEmail: String = email.value,
        language: String = "pt",
        products: String = "[]",
    ): String =
        """
        {
          "person": {"email": "$rawEmail", "name": "Ana Ferreira", "language": "$language"},
          "account": {"name": "Casa Ferreira", "products": $products}
        }
        """

    private fun RestTestClient.ResponseSpec.refusedWith(vararg errors: Pair<String, String>) {
        val body =
            expectStatus()
                .isEqualTo(422)
                .expectBody<Map<String, Any?>>()
                .returnResult()
                .responseBody
        body?.get("code") shouldBe "request.invalid"
        @Suppress("UNCHECKED_CAST")
        val fields =
            (body?.get("errors") as List<Map<String, Any?>>).map {
                it["field"] to
                    it["code"]
            }
        fields shouldBe errors.toList()
    }

    private companion object {
        const val PATH = "/admin/invites"
    }
}
