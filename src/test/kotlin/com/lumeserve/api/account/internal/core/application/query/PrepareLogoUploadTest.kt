package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration

@Import(AccountFixtures::class, IdentityFixtures::class)
class PrepareLogoUploadTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `gets a URL to upload to a pending key of the account's, for 10 minutes`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            val upload =
                ask(PrepareLogoUpload.Query(account.id, "image/png", 1024), by = owner.actor)

            // then
            upload.key.value shouldMatch
                Regex("^${FileKeys.pendingPrefix(account.id)}[0-9a-f-]{36}$")
            files.signedTypeOf(upload.key) shouldBe "image/png"
            upload.expiresAt shouldBe clock.instant().plus(Duration.ofMinutes(10))
            files.files.keys.none { it.value.contains(account.id.value.toString()) } shouldBe true
        }

        @Test
        fun `accepts a declared type in any case, and a file of exactly 2 MB`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            val upload =
                ask(
                    PrepareLogoUpload.Query(account.id, " IMAGE/WebP ", 2_097_152),
                    by = owner.actor,
                )

            // then
            files.signedTypeOf(upload.key) shouldBe "image/webp"
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a type that isn't PNG, JPEG or WebP, on contentType`() {
            // when
            val refusal = refusalOf("application/pdf", 1024)

            // then

            refusal.errors.single().field shouldBe "contentType"
            refusal.errors
                .single()
                .code.key shouldBe "account.logo.wrong_type"
            refusal.errors.single().params shouldBe
                mapOf("allowed" to listOf("image/png", "image/jpeg", "image/webp"))
        }

        @Test
        fun `a file over 2 MB, on size`() {
            // when
            val refusal = refusalOf("image/png", 2_097_153)

            // then

            refusal.errors.single().field shouldBe "size"
            refusal.errors
                .single()
                .code.key shouldBe "account.logo.too_large"
            refusal.errors.single().params shouldBe mapOf("max" to 2_097_152L)
        }

        @Test
        fun `a person who isn't a member of the account`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when / then
            shouldThrow<NotAllowed> {
                ask(PrepareLogoUpload.Query(account.id, "image/png", 1024), by = stranger.actor)
            }
        }

        private fun refusalOf(
            contentType: String,
            size: Long,
        ): Invalid {
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            return shouldThrow<Invalid> {
                ask(PrepareLogoUpload.Query(account.id, contentType, size), by = owner.actor)
            }
        }
    }
}
