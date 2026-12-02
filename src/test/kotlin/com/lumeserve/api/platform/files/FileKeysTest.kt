package com.lumeserve.api.platform.files

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class FileKeysTest {
    private val account =
        AccountId.new(
            Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC),
        )
    private val uuid = "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"

    @Test
    fun `a pending key is under the account's pending prefix, with a random UUID`() {
        // when
        val key = FileKeys.pending(account)

        // then
        key.value shouldMatch "pending/accounts/${account.value}/$uuid"
    }

    @Test
    fun `a final key is under the account's module, with a random UUID and the type's extension`() {
        // when
        val key = FileKeys.final(account, Module.ACCOUNT, FileType.JPEG)

        // then
        key.value shouldMatch "accounts/${account.value}/account/$uuid\\.jpg"
    }

    @Test
    fun `no two keys are the same`() {
        // when
        val first = FileKeys.pending(account)
        val second = FileKeys.pending(account)

        // then
        first shouldNotBe second
    }
}
