package com.lumeserve.api.platform.files

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FileRulesTest {
    private val logo =
        FileRules(
            types = setOf(FileType.PNG, FileType.JPEG, FileType.WEBP),
            maxSize = 2_097_152,
            wrongType = "account.logo.wrong_type",
            tooLarge = "account.logo.too_large",
            notUploaded = "account.logo.not_uploaded",
        )

    @Test
    fun `a file of an allowed type and size is accepted as its real type`() {
        // given
        val file = stored(FileBytes.JPEG, size = 2_097_152)

        // when
        val type = logo.check(file)

        // then
        type shouldBe FileType.JPEG
    }

    @Test
    fun `a file whose bytes aren't an allowed type is refused with the allowed types`() {
        // given
        val file = stored(FileBytes.PDF, size = 1_000)

        // when
        val refusal = shouldThrow<InvalidValue> { logo.check(file) }

        // then
        refusal.code shouldBe "account.logo.wrong_type"
        refusal.params shouldBe mapOf("allowed" to listOf("image/png", "image/jpeg", "image/webp"))
    }

    @Test
    fun `a file of no known type is refused as the wrong type`() {
        // given
        val file = stored("GIF89a".toByteArray(), size = 1_000)

        // when
        val refusal = shouldThrow<InvalidValue> { logo.check(file) }

        // then
        refusal.code shouldBe "account.logo.wrong_type"
    }

    @Test
    fun `a file over the largest size is refused with the largest size`() {
        // given
        val file = stored(FileBytes.PNG, size = 2_097_153)

        // when
        val refusal = shouldThrow<InvalidValue> { logo.check(file) }

        // then
        refusal.code shouldBe "account.logo.too_large"
        refusal.params shouldBe mapOf("max" to 2_097_152L)
    }

    @Test
    fun `a declared type and size within the rules are accepted as that type`() {
        // when
        val type = logo.checkDeclared("image/webp", 2_097_152)

        // then
        type shouldBe FileType.WEBP
    }

    @Test
    fun `a declared type outside the rules is refused with the allowed types`() {
        // when
        val refusal = shouldThrow<InvalidValue> { logo.checkDeclared("application/pdf", 1_000) }

        // then
        refusal.code shouldBe "account.logo.wrong_type"
        refusal.params shouldBe mapOf("allowed" to listOf("image/png", "image/jpeg", "image/webp"))
    }

    @Test
    fun `a declared type no file type has is refused as the wrong type`() {
        // when
        val refusal = shouldThrow<InvalidValue> { logo.checkDeclared("image/gif", 1_000) }

        // then
        refusal.code shouldBe "account.logo.wrong_type"
    }

    @Test
    fun `a declared size over the largest is refused with the largest size`() {
        // when
        val refusal = shouldThrow<InvalidValue> { logo.checkDeclared("image/png", 2_097_153) }

        // then
        refusal.code shouldBe "account.logo.too_large"
        refusal.params shouldBe mapOf("max" to 2_097_152L)
    }

    private fun stored(
        firstBytes: ByteArray,
        size: Long,
    ) = StoredFile(FileKey("pending/accounts/a/b"), size, firstBytes, "etag")
}
