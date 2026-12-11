package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.files.FileBytes
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class WinePhotoWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
    private val files: FakeFileStore,
) : WebTest(client) {
    @Nested
    inner class `Prepare an upload` {
        @Test
        fun `answers 200 with the URL, the pending key and when it expires`() {
            // given
            val (account, owner) = aSeller()
            val pending = "${FileKeys.pendingPrefix(account)}[0-9a-f-]{36}"

            // when
            val response =
                prepare(owner, account, """{"contentType": "image/png", "size": 1024}""")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.url")
                .value(String::class.java) {
                    it shouldMatch Regex("^https://uploads\\.test/$pending$")
                }.jsonPath("$.key")
                .value(String::class.java) { it shouldMatch Regex("^$pending$") }
                .jsonPath("$.expiresAt")
                .exists()
        }

        @Test
        fun `a type that isn't PNG, JPEG or WebP is refused on contentType`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = prepare(owner, account, """{"contentType": "image/gif", "size": 1024}""")

            // then
            response.shouldBeRefusedOn("contentType", "listing.photo.wrong_type")
        }

        @Test
        fun `a file over 5 MB is refused on size`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response =
                prepare(owner, account, """{"contentType": "image/png", "size": 5242881}""")

            // then
            response.shouldBeRefusedOn("size", "listing.photo.too_large")
        }
    }

    @Nested
    inner class `Change the photo` {
        @Test
        fun `answers 200 with the wine, its photo's URL that getting it answers too`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PNG)

            // when
            val response = change(owner, account, wine, """{"version": 0, "key": "$pending"}""")

            // then
            val photo = files.list(FileKeys.prefix(account, Module.LISTING)).single().key
            val url = files.publicUrl(photo).toString()
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.photoUrl")
                .isEqualTo(url)
                .jsonPath("$.version")
                .isEqualTo(1)
            client
                .get()
                .uri("/accounts/{accountId}/cellar/wines/{wineId}", account.value, wine.value)
                .headers(signedIn.signedIn(owner))
                .exchange()
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.photoUrl")
                .isEqualTo(url)
        }

        @Test
        fun `a file that isn't an image is refused on key`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PDF)

            // when
            val response = change(owner, account, wine, """{"version": 0, "key": "$pending"}""")

            // then
            response.shouldBeRefusedOn("key", "listing.photo.wrong_type")
        }

        @Test
        fun `no version is malformed, on version`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PNG)

            // when
            val response = change(owner, account, wine, """{"key": "$pending"}""")

            // then
            response.shouldBeMalformedOn("version")
        }

        @Test
        fun `a version that isn't the wine's is 409 stale`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PNG)

            // when
            val response = change(owner, account, wine, """{"version": 3, "key": "$pending"}""")

            // then
            response.shouldAnswer(409, "conflict.stale")
        }

        @Test
        fun `a wine not in the account is 404 not found`() {
            // given
            val (account, owner) = aSeller()
            val pending = uploaded(account, FileBytes.PNG)

            // when
            val response =
                change(
                    owner,
                    account,
                    ListingId(UUID.randomUUID()),
                    """{"version": 0, "key": "$pending"}""",
                )

            // then
            response.shouldAnswer(404, "cellar.wine.not_found")
        }

        @Test
        fun `R2 not answering is 503 server unavailable`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PNG)
            files.unavailableAt(pending)

            // when
            val response = change(owner, account, wine, """{"version": 0, "key": "$pending"}""")

            // then
            response.shouldAnswer(503, "server.unavailable")
        }
    }

    @Nested
    inner class `Remove the photo` {
        @Test
        fun `answers 200 with the wine, without a photo`() {
            // given
            val (account, owner) = aSeller()
            val photo = FileKeys.final(account, Module.LISTING, FileType.PNG)
            files.put(photo, FileBytes.PNG)
            val wine = wines.aWine(account, photo = photo).wine.listing

            // when
            val response = remove(owner, account, wine, "?version=0")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.photoUrl")
                .doesNotExist()
                .jsonPath("$.version")
                .isEqualTo(1)
        }

        @Test
        fun `without its version is malformed, on version`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            val response = remove(owner, account, wine, "")

            // then
            response.shouldBeMalformedOn("version")
        }

        @Test
        fun `a version that isn't the wine's is 409 stale`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            val response = remove(owner, account, wine, "?version=3")

            // then
            response.shouldAnswer(409, "conflict.stale")
        }

        @Test
        fun `a wine not in the account is 404 not found`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = remove(owner, account, ListingId(UUID.randomUUID()), "?version=0")

            // then
            response.shouldAnswer(404, "cellar.wine.not_found")
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun uploaded(
        account: AccountId,
        bytes: ByteArray,
    ): FileKey = FileKeys.pending(account).also { files.put(it, bytes) }

    private fun RestTestClient.ResponseSpec.shouldBeRefusedOn(
        field: String,
        code: String,
    ) {
        expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo(code)
    }

    private fun RestTestClient.ResponseSpec.shouldBeMalformedOn(field: String) {
        expectStatus()
            .isEqualTo(400)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.malformed")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo("request.field.malformed")
    }

    private fun RestTestClient.ResponseSpec.shouldAnswer(
        status: Int,
        code: String,
    ) {
        expectStatus()
            .isEqualTo(status)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo(code)
    }

    private fun prepare(
        person: TestPerson,
        account: AccountId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri(
                "/accounts/{accountId}/cellar/wines/{wineId}/photo/upload",
                account.value,
                UUID.randomUUID(),
            ).headers(signedIn.signedIn(person))
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()

    private fun change(
        person: TestPerson,
        account: AccountId,
        wine: ListingId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .put()
            .uri("/accounts/{accountId}/cellar/wines/{wineId}/photo", account.value, wine.value)
            .headers(signedIn.signedIn(person))
            .headers { it.set("Idempotency-Key", aKey()) }
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()

    private fun remove(
        person: TestPerson,
        account: AccountId,
        wine: ListingId,
        query: String,
    ): RestTestClient.ResponseSpec =
        client
            .delete()
            .uri(
                "/accounts/{accountId}/cellar/wines/{wineId}/photo$query",
                account.value,
                wine.value,
            ).headers(signedIn.signedIn(person))
            .headers { it.set("Idempotency-Key", aKey()) }
            .exchange()

    private fun aKey() = CommandId.new(Clock.systemUTC()).value.toString()
}
