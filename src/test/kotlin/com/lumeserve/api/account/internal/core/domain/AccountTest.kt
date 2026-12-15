package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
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
        fun `opens an account with no logo, WhatsApp or products, in Portuguese alone`() {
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
            account.languages shouldBe Languages.of(listOf(Language.PT))
            account.openedAt shouldBe now
            account.version shouldBe 0
        }
    }

    @Nested
    inner class ChangeDetails {
        @Test
        fun `changes the name and the WhatsApp, answering whether anything changed`() {
            // given
            val account = anAccount()
            val whatsapp = PhoneNumber.of("+351912345678")

            // when
            val first = account.changeDetails(AccountName.of("Casa Ferreira"), whatsapp)
            val again = account.changeDetails(AccountName.of("Casa Ferreira"), whatsapp)

            // then
            first shouldBe true
            again shouldBe false
            account.name.value shouldBe "Casa Ferreira"
            account.whatsapp shouldBe whatsapp
        }

        @Test
        fun `removes the WhatsApp`() {
            // given
            val account = anAccount()
            account.changeDetails(account.name, PhoneNumber.of("+351912345678"))

            // when
            val changed = account.changeDetails(account.name, null)

            // then
            changed shouldBe true
            account.whatsapp.shouldBeNull()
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

    @Nested
    inner class TurnOff {
        @Test
        fun `turns a product off, answering whether anything changed`() {
            // given
            val account = anAccount(products = setOf(Module.CELLAR))

            // when
            val first = account.turnOff(Module.CELLAR)
            val again = account.turnOff(Module.CELLAR)

            // then
            first shouldBe true
            again shouldBe false
            account.products.shouldBeEmpty()
        }
    }

    @Nested
    inner class Changes {
        @Test
        fun `names the products turned on and off since it was loaded`() {
            // given
            val account = anAccount(products = setOf(Module.CELLAR, Module.MENU))

            // when
            account.turnOn(Module.STOCK)
            account.turnOff(Module.MENU)

            // then
            account.turnedOn shouldBe setOf(Module.STOCK)
            account.turnedOff shouldBe setOf(Module.MENU)
        }

        @Test
        fun `names none when a product is turned off and on again`() {
            // given
            val account = anAccount(products = setOf(Module.CELLAR))

            // when
            account.turnOff(Module.CELLAR)
            account.turnOn(Module.CELLAR)

            // then
            account.turnedOn.shouldBeEmpty()
            account.turnedOff.shouldBeEmpty()
        }
    }

    @Nested
    inner class Logo {
        @Test
        fun `changes the logo, answering whether it changed`() {
            // given
            val account = anAccount()
            val logo = FileKey("accounts/${account.id.value}/account/${UUID.randomUUID()}.png")

            // when
            val first = account.changeLogo(logo)
            val again = account.changeLogo(logo)

            // then
            first shouldBe true
            again shouldBe false
            account.logo shouldBe logo
        }

        @Test
        fun `removes the logo, answering whether there was one`() {
            // given
            val account = anAccount()
            account.changeLogo(
                FileKey("accounts/${account.id.value}/account/${UUID.randomUUID()}.png"),
            )

            // when
            val first = account.removeLogo()
            val again = account.removeLogo()

            // then
            first shouldBe true
            again shouldBe false
            account.logo.shouldBeNull()
        }
    }

    @Nested
    inner class `Its address` {
        @Test
        fun `claims an address, answering whether it changed`() {
            // given
            val account = anAccount()
            val first = PublicAddress.of("quinta-x")
            val second = PublicAddress.of("quinta-y")

            // when
            val claimed = account.claimAddress(first)
            val again = account.claimAddress(first)
            val replaced = account.claimAddress(second)

            // then
            claimed shouldBe true
            again shouldBe false
            replaced shouldBe true
            account.address shouldBe second
        }
    }

    @Nested
    inner class `Its languages` {
        @Test
        fun `changes them, order included, answering whether they changed`() {
            // given
            val account = anAccount()
            val both = Languages.of(listOf(Language.PT, Language.EN))

            // when
            val added = account.changeLanguages(both)
            val again = account.changeLanguages(both)
            val swapped = account.changeLanguages(Languages.of(listOf(Language.EN, Language.PT)))

            // then
            added shouldBe true
            again shouldBe false
            swapped shouldBe true
            account.languages.values shouldBe listOf(Language.EN, Language.PT)
        }

        @Test
        fun `names the languages removed since it was loaded`() {
            // given
            val account = anAccount()

            // when
            account.changeLanguages(Languages.of(listOf(Language.EN)))

            // then
            account.removedLanguages shouldBe listOf(Language.PT)
        }

        @Test
        fun `names none when a language is only added or the main one swapped`() {
            // given
            val account = anAccount()

            // when
            account.changeLanguages(Languages.of(listOf(Language.EN, Language.PT)))

            // then
            account.removedLanguages.shouldBeEmpty()
        }
    }

    private fun anAccount(products: Set<Module>) =
        Account(
            AccountId(UUID.randomUUID()),
            AccountName.of("Tasca"),
            null,
            null,
            products,
            null,
            Languages.DEFAULT,
            now,
            0,
        )

    private fun anAccount() =
        Account.open(AccountId(UUID.randomUUID()), AccountName.of("Tasca"), now)
}
