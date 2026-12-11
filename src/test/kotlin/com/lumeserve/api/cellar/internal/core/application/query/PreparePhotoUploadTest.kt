package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class PreparePhotoUploadTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `gets a URL to a pending key of the account's for 10 minutes, not reading the wine`() {
            // given
            val (account, owner) = aSeller()

            // when
            val upload = prepare(account, owner, "image/png", 1024)

            // then
            upload.key.value shouldMatch
                Regex("^${FileKeys.pendingPrefix(account)}[0-9a-f-]{36}$")
            files.signedTypeOf(upload.key) shouldBe "image/png"
            upload.expiresAt shouldBe clock.instant().plus(Duration.ofMinutes(10))
            files.files.keys.none { it.value.contains(account.value.toString()) } shouldBe true
        }

        @Test
        fun `accepts a declared JPEG or WebP, and a file of exactly 5 MB`() {
            // given
            val (account, owner) = aSeller()

            // when
            val jpeg = prepare(account, owner, "image/jpeg", 5_242_880)
            val webp = prepare(account, owner, "image/webp", 1024)

            // then
            files.signedTypeOf(jpeg.key) shouldBe "image/jpeg"
            files.signedTypeOf(webp.key) shouldBe "image/webp"
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a type that isn't PNG, JPEG or WebP, on contentType, with the types allowed`() {
            // given
            val (account, owner) = aSeller()

            // when
            val refusal = shouldThrow<Invalid> { prepare(account, owner, "image/gif", 1024) }

            // then
            val error = refusal.errors.single()
            error.field shouldBe "contentType"
            error.code.key shouldBe "listing.photo.wrong_type"
            error.params shouldBe
                mapOf("allowed" to listOf("image/png", "image/jpeg", "image/webp"))
        }

        @Test
        fun `a file over 5 MB, on size, with the maximum`() {
            // given
            val (account, owner) = aSeller()

            // when
            val refusal = shouldThrow<Invalid> { prepare(account, owner, "image/png", 5_242_881) }

            // then
            val error = refusal.errors.single()
            error.field shouldBe "size"
            error.code.key shouldBe "listing.photo.too_large"
            error.params shouldBe mapOf("max" to 5_242_880L)
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { prepare(account, owner, "image/png", 1024) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar photos upload, as access denied`() {
            // given
            val (account, _) = aSeller()

            // when
            val result = attempt { prepare(account, people.aPerson(), "image/png", 1024) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun prepare(
        account: AccountId,
        by: TestPerson,
        contentType: String,
        size: Long,
    ) = ask(
        PreparePhotoUpload.Query(account, ListingId(UUID.randomUUID()), contentType, size),
        by = by.actor,
    )
}
