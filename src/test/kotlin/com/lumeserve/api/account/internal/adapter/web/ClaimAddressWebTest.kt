package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class ClaimAddressWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `sets the address, trimmed and lowercased, answering 200 with the account`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val address = anAddress()

            // when
            val response = claim(owner, account.id, " ${address.uppercase()} ")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo(account.id.value.toString())
                .jsonPath("$.address")
                .isEqualTo(address)
                .jsonPath("$.permissions[?(@ == 'account:address:claim')]")
                .exists()
                .jsonPath("$.version")
                .isEqualTo(account.version)
            accounts.load(account.id).address shouldBe PublicAddress.of(address)
        }

        @Test
        fun `claiming a new address frees the old one at once, for another account`() {
            // given
            val old = anAddress()
            val account = accounts.anAccount(address = PublicAddress.of(old))
            val owner = people.anOwner(account.id)
            val other = accounts.anAccount()
            val otherOwner = people.anOwner(other.id)

            // when
            claim(owner, account.id, anAddress()).expectStatus().isOk
            val response = claim(otherOwner, other.id, old)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.address")
                .isEqualTo(old)
            accounts.load(other.id).address shouldBe PublicAddress.of(old)
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a person who isn't a member answers 403`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when
            val response = claim(stranger, account.id, anAddress())

            // then
            response.expectStatus().isForbidden
            accounts.load(account.id).address shouldBe null
        }

        @Test
        fun `an address that isn't 3 to 40 letters, digits and single hyphens is invalid`() {
            refusedOn("account.address.invalid", "-quinta")
        }

        @Test
        fun `a blank address is invalid`() {
            refusedOn("account.address.invalid", " ")
        }

        @Test
        fun `one of lume's own words is reserved`() {
            refusedOn("account.address.reserved", "Cellar")
        }

        @Test
        fun `another account's address is taken`() {
            val address = anAddress()
            accounts.anAccount(address = PublicAddress.of(address))
            refusedOn("account.address.taken", address)
        }
    }

    private fun refusedOn(
        code: String,
        address: String,
    ) {
        // given
        val account = accounts.anAccount()
        val owner = people.anOwner(account.id)

        // when
        val response = claim(owner, account.id, address)

        // then
        response
            .expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors.length()")
            .isEqualTo(1)
            .jsonPath("$.errors[0].field")
            .isEqualTo("address")
            .jsonPath("$.errors[0].code")
            .isEqualTo(code)
        accounts.load(account.id).address shouldBe null
    }

    private fun anAddress() = "a-${UUID.randomUUID().toString().take(8)}"

    private fun claim(
        person: TestPerson,
        account: AccountId,
        address: String,
    ): RestTestClient.ResponseSpec =
        client
            .put()
            .uri("/accounts/{accountId}/address", account.value)
            .headers(signedIn.signedIn(person))
            .headers {
                it.set(
                    "Idempotency-Key",
                    CommandId.new(Clock.systemUTC()).value.toString(),
                )
            }.contentType(MediaType.APPLICATION_JSON)
            .body("""{"address": "$address"}""")
            .exchange()
}
