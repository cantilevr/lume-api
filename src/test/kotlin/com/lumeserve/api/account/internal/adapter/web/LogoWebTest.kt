package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.files.FileBytes
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class LogoWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val files: FakeFileStore,
) : WebTest(client) {
    @Nested
    inner class `Prepare an upload` {
        @Test
        fun `answers 200 with the URL, the pending key and when it expires`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val pending = "${FileKeys.pendingPrefix(account.id)}[0-9a-f-]{36}"

            // when
            val response =
                prepare(owner, account.id, """{"contentType": "image/png", "size": 1024}""")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.url")
                .value(String::class.java) {
                    it shouldMatch
                        Regex("^https://uploads\\.test/$pending$")
                }.jsonPath("$.key")
                .value(String::class.java) { it shouldMatch Regex("^$pending$") }
                .jsonPath("$.expiresAt")
                .exists()
        }

        @Test
        fun `a type that isn't PNG, JPEG or WebP is refused on contentType`() {
            refused(
                prepareBody = """{"contentType": "image/gif", "size": 1024}""",
                field = "contentType",
                code = "account.logo.wrong_type",
            )
        }

        @Test
        fun `a file over 2 MB is refused on size`() {
            refused(
                prepareBody = """{"contentType": "image/png", "size": 2097153}""",
                field = "size",
                code = "account.logo.too_large",
            )
        }
    }

    @Nested
    inner class `Change the logo` {
        @Test
        fun `answers 200 with the account, its logo's URL that getting it answers too`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val pending = uploaded(account.id, FileBytes.PNG)

            // when
            val response =
                change(owner, account.id, """{"version": ${account.version}, "key": "$pending"}""")

            // then
            val logo = accounts.load(account.id).logo.shouldNotBeNull()
            val url = files.publicUrl(logo).toString()
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.logoUrl")
                .isEqualTo(url)
                .jsonPath("$.version")
                .isEqualTo(account.version + 1)
            get(owner, account.id)
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.logoUrl")
                .isEqualTo(url)
        }

        @Test
        fun `a key from another account is refused as not uploaded`() {
            // given
            val other = uploaded(accounts.anAccount().id, FileBytes.PNG)

            // when / then
            refused(changeKey = other, field = "key", code = "account.logo.not_uploaded")
        }

        @Test
        fun `a file that isn't an image is refused as the wrong type`() {
            refused(changeBytes = FileBytes.PDF, field = "key", code = "account.logo.wrong_type")
        }

        @Test
        fun `a file over 2 MB is refused as too large`() {
            refused(
                changeBytes = FileBytes.PNG + ByteArray(2 * 1024 * 1024),
                field = "key",
                code = "account.logo.too_large",
            )
        }

        @Test
        fun `R2 not answering answers 503 server unavailable, without Retry-After`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val pending = uploaded(account.id, FileBytes.PNG)
            files.unavailable = true

            // when
            val response =
                try {
                    change(
                        owner,
                        account.id,
                        """{"version": ${account.version}, "key": "$pending"}""",
                    ).expectStatus()
                        .isEqualTo(503)
                        .expectHeader()
                        .doesNotExist("Retry-After")
                        .expectBody()
                        .jsonPath("$.code")
                        .isEqualTo("server.unavailable")
                } finally {
                    files.unavailable = false
                }

            // then
            response.jsonPath("$.traceId").exists()
        }
    }

    @Nested
    inner class `Remove the logo` {
        @Test
        fun `answers 200 with the account, without a logo`() {
            // given
            val logo = FileKey("accounts/${UUID.randomUUID()}/account/${UUID.randomUUID()}.png")
            val account = accounts.anAccount(logo = logo)
            val owner = people.anOwner(account.id)

            // when
            val response =
                client
                    .delete()
                    .uri(
                        "/accounts/{accountId}/logo?version={version}",
                        account.id.value,
                        account.version,
                    ).headers(signedIn.signedIn(owner))
                    .headers { it.set("Idempotency-Key", aKey()) }
                    .exchange()

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.logoUrl")
                .doesNotExist()
                .jsonPath("$.version")
                .isEqualTo(account.version + 1)
        }
    }

    private fun refused(
        prepareBody: String? = null,
        changeKey: FileKey? = null,
        changeBytes: ByteArray? = null,
        field: String,
        code: String,
    ) {
        // given
        val account = accounts.anAccount()
        val owner = people.anOwner(account.id)

        // when
        val response =
            if (prepareBody != null) {
                prepare(owner, account.id, prepareBody)
            } else {
                val key = changeKey ?: uploaded(account.id, checkNotNull(changeBytes))
                change(owner, account.id, """{"version": ${account.version}, "key": "$key"}""")
            }

        // then
        response
            .expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo(code)
    }

    private fun uploaded(
        account: AccountId,
        bytes: ByteArray,
    ): FileKey = FileKeys.pending(account).also { files.put(it, bytes) }

    private fun prepare(
        person: TestPerson,
        account: AccountId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri("/accounts/{accountId}/logo/upload", account.value)
            .headers(signedIn.signedIn(person))
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()

    private fun change(
        person: TestPerson,
        account: AccountId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .put()
            .uri("/accounts/{accountId}/logo", account.value)
            .headers(signedIn.signedIn(person))
            .headers { it.set("Idempotency-Key", aKey()) }
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()

    private fun get(
        person: TestPerson,
        account: AccountId,
    ): RestTestClient.ResponseSpec =
        client
            .get()
            .uri("/accounts/{accountId}", account.value)
            .headers(signedIn.signedIn(person))
            .exchange()

    private fun aKey() = CommandId.new(Clock.systemUTC()).value.toString()
}
