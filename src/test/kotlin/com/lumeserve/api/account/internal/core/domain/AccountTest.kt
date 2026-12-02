package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class AccountTest {
    private val now = Instant.parse("2026-12-02T10:00:00Z")

    @Nested
    inner class Open {
        @Test
        fun `opens an account with no logo, WhatsApp or products`() {
            // given
            val id = AccountId(UUID.randomUUID())

            // when
            val account = Account.open(id, AccountName.of("Tasca"), now)

            // then
            account.id shouldBe id
            account.name.value shouldBe "Tasca"
            account.logo.shouldBeNull()
            account.whatsapp.shouldBeNull()
            account.products.shouldBeEmpty()
            account.openedAt shouldBe now
            account.version shouldBe 0
        }
    }

    @Nested
    inner class TurnOn {
        @Test
        fun `turns a product on, answering whether anything changed`() {
            // given
            val account = anAccount()

            // when
            val first = account.turnOn(Module.CELLAR)
            val again = account.turnOn(Module.CELLAR)

            // then
            first shouldBe true
            again shouldBe false
            account.products shouldBe setOf(Module.CELLAR)
        }

        @Test
        fun `refuses a module that isn't a product`() {
            // given
            val account = anAccount()

            // when
            shouldThrow<IllegalArgumentException> { account.turnOn(Module.IDENTITY) }

            // then
            account.products.shouldBeEmpty()
        }
    }

    private fun anAccount() =
        Account.open(AccountId(UUID.randomUUID()), AccountName.of("Tasca"), now)
}
