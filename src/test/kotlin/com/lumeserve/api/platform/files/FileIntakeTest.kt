package com.lumeserve.api.platform.files

import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.util.UUID

class FileIntakeTest {
    private val clock = TestClock()
    private val files = FakeFileStore(clock)
    private val intake = FileIntake(files, clock)
    private val account = AccountId.new(clock)
    private val rules =
        FileRules(
            types = setOf(FileType.PNG, FileType.JPEG, FileType.WEBP),
            maxSize = 1_000,
            wrongType = "listing.photo.wrong_type",
            tooLarge = "listing.photo.too_large",
            notUploaded = "listing.photo.not_uploaded",
        )
    private val uuid = "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"

    @Nested
    inner class `Preparing an upload` {
        @Test
        fun `signs a fresh pending key of the account as the declared type, for 10 minutes`() {
            // when
            val upload = intake.prepareUpload(account, rules, "image/webp", 1_000)

            // then
            upload.key.value shouldMatch "pending/accounts/${account.value}/$uuid"
            upload.url shouldBe URI.create("https://uploads.test/${upload.key.value}")
            upload.expiresAt shouldBe clock.now().plus(Duration.ofMinutes(10))
            files.signedTypeOf(upload.key) shouldBe "image/webp"
            files.signedTtlOf(upload.key) shouldBe Duration.ofMinutes(10)
        }

        @Test
        fun `refuses a declared type the rules don't allow`() {
            // when
            val refusal =
                shouldThrow<InvalidValue> {
                    intake.prepareUpload(account, rules, "application/pdf", 1_000)
                }

            // then
            refusal.code shouldBe "listing.photo.wrong_type"
        }

        @Test
        fun `refuses a declared size over the rules' largest`() {
            // when
            val refusal =
                shouldThrow<InvalidValue> {
                    intake.prepareUpload(account, rules, "image/png", 1_001)
                }

            // then
            refusal.code shouldBe "listing.photo.too_large"
        }
    }

    @Nested
    inner class `Accepting a file` {
        @Test
        fun `copies it under the module's prefix as its real type`() {
            // given
            val pending = uploaded(FileBytes.WEBP)

            // when
            val final = intake.accept(account, Module.LISTING, pending, rules)

            // then
            final.value shouldMatch "accounts/${account.value}/listing/$uuid\\.webp"
            files.typeOf(final) shouldBe FileType.WEBP
        }

        @Test
        fun `refuses a key of another account's pending prefix as not uploaded`() {
            // given
            val other = FileKeys.pending(AccountId.new(clock))
            files.put(other, FileBytes.PNG)

            // when / then
            refused(other, "listing.photo.not_uploaded")
        }

        @Test
        fun `refuses a key of the pending prefix but not a pending key's shape as not uploaded`() {
            // given
            val odd = FileKey("${FileKeys.pendingPrefix(account)}nested/${UUID.randomUUID()}")
            files.put(odd, FileBytes.PNG)

            // when / then
            refused(odd, "listing.photo.not_uploaded")
        }

        @Test
        fun `refuses an accepted file's key as not uploaded`() {
            // given
            val final = FileKeys.final(account, Module.LISTING, FileType.PNG)
            files.put(final, FileBytes.PNG)

            // when / then
            refused(final, "listing.photo.not_uploaded")
        }

        @Test
        fun `refuses a key with nothing at it as not uploaded`() {
            // when / then
            refused(FileKeys.pending(account), "listing.photo.not_uploaded")
        }

        @Test
        fun `refuses a file replaced while it was checked as not uploaded, copying nothing`() {
            // given
            val pending = uploaded(FileBytes.PNG)
            files.replacedOnceDescribed(pending)

            // when
            refused(pending, "listing.photo.not_uploaded")

            // then
            files.files.keys shouldBe setOf(pending)
        }

        @Test
        fun `refuses a file whose bytes aren't a type the rules allow`() {
            // when / then
            refused(uploaded(FileBytes.PDF), "listing.photo.wrong_type")
        }

        @Test
        fun `refuses a file over the rules' largest size`() {
            // when / then
            refused(uploaded(FileBytes.PNG + ByteArray(1_000)), "listing.photo.too_large")
        }

        private fun refused(
            key: FileKey,
            code: String,
        ) {
            val refusal =
                shouldThrow<InvalidValue> { intake.accept(account, Module.LISTING, key, rules) }
            refusal.code shouldBe code
        }
    }

    @Nested
    inner class `Unused files` {
        @Test
        fun `are the account's module's files not current, written a day or more ago`() {
            // given
            val unused = stored(Module.LISTING)
            val current = stored(Module.LISTING)
            stored(Module.ACCOUNT)
            val otherAccount = AccountId.new(clock)
            files.put(FileKeys.final(otherAccount, Module.LISTING, FileType.PNG), FileBytes.PNG)

            // when
            val found = intakeAfter(DAY).unused(account, Module.LISTING, setOf(current))

            // then
            found shouldContainExactlyInAnyOrder listOf(unused)
        }

        @Test
        fun `leave a file written under a day ago`() {
            // given
            stored(Module.LISTING)

            // when
            val found =
                intakeAfter(DAY.minusNanos(1_000)).unused(account, Module.LISTING, emptySet())

            // then
            found shouldBe emptyList()
        }

        @Test
        fun `are deleted when asked`() {
            // given
            val unused = stored(Module.LISTING)
            val kept = stored(Module.LISTING)

            // when
            intake.delete(listOf(unused))

            // then
            files.files.keys shouldBe setOf(kept)
        }
    }

    @Test
    fun `a public file's address is the store's`() {
        // given
        val key = FileKeys.final(account, Module.LISTING, FileType.PNG)

        // when / then
        intake.publicUrl(key) shouldBe files.publicUrl(key)
    }

    private fun intakeAfter(time: Duration) = FileIntake(files, Clock.offset(clock, time))

    private fun uploaded(bytes: ByteArray): FileKey {
        val key = FileKeys.pending(account)
        files.put(key, bytes)
        return key
    }

    private fun stored(module: Module): FileKey {
        val key = FileKeys.final(account, module, FileType.PNG)
        files.put(key, FileBytes.PNG)
        return key
    }

    private companion object {
        val DAY: Duration = Duration.ofDays(1)
    }
}
