package com.lumeserve.api.account.internal.adapter.persistence

import com.lumeserve.api.account.internal.core.application.service.AccountReader
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, AccountFixtures::class, CommandRows::class)
class AccountRepositoryTest(
    private val builder: AccountBuilder,
    private val reader: AccountReader,
    private val rows: AccountRows,
    private val commands: CommandRows,
    private val clock: Clock,
) {
    @Nested
    inner class Update {
        @Test
        fun `inserts the products turned on, at the time given`() {
            // given
            val account = builder.load(builder.anAccount(products = setOf(Module.CELLAR)).id)
            val later = account.openedAt + Duration.ofDays(1)
            account.turnOn(Module.MENU)

            // when
            val saved = builder.save(account.id, account, later)

            // then
            saved shouldBe true
            rows.turnedOnAt(account.id) shouldBe
                mapOf("cellar" to account.openedAt, "menu" to later)
        }

        @Test
        fun `deletes the products no longer on`() {
            // given
            val opened = builder.anAccount(products = setOf(Module.CELLAR, Module.MENU))
            val account = builder.load(opened.id)
            account.turnOff(Module.CELLAR)

            // when
            builder.save(account.id, account, clock.instant())

            // then
            rows.turnedOnAt(account.id).keys shouldBe setOf("menu")
        }

        @Test
        fun `keeps a product another writer turned on since this account was loaded`() {
            // given
            val account = builder.anAccount(products = setOf(Module.CELLAR))
            val loaded = builder.load(account.id)
            val other = builder.load(account.id)
            other.turnOn(Module.STOCK)
            builder.save(account.id, other, clock.instant())

            // when
            loaded.turnOn(Module.MENU)
            builder.save(account.id, loaded, clock.instant())

            // then
            rows.turnedOnAt(account.id).keys shouldBe setOf("cellar", "menu", "stock")
        }

        @Test
        fun `leaves the account's row alone when only products change`() {
            // given
            val account = builder.anAccount()
            val before = commands.changes(account.id).size
            account.turnOn(Module.CELLAR)

            // when
            builder.save(account.id, account, clock.instant())

            // then
            rows.versionOf(account.id) shouldBe account.version
            commands.changes(account.id).drop(before).map { it.table } shouldBe
                listOf("account.account_product")
        }

        @Test
        fun `writes the account's row when its details change, raising its version`() {
            // given
            val account = builder.anAccount()

            // when
            val saved =
                builder.save(
                    account.id,
                    account.with(whatsapp = PhoneNumber.of("+351912345678")),
                    clock.instant(),
                )

            // then
            saved shouldBe true
            rows.versionOf(account.id) shouldBe account.version + 1
        }

        @Test
        fun `answers false, writing nothing, when the version moved on`() {
            // given
            val account = builder.anAccount()
            builder.save(account.id, account.with(name = AccountName.of("First")), clock.instant())

            // when
            val saved =
                builder.save(
                    account.id,
                    account.with(name = AccountName.of("Second")),
                    clock.instant(),
                )

            // then
            saved shouldBe false
            rows.versionOf(account.id) shouldBe account.version + 1
        }

        @Test
        fun `answers false when the version moved on to the same details`() {
            // given
            val account = builder.anAccount()
            builder.save(account.id, account.with(name = AccountName.of("Same")), clock.instant())

            // when
            val saved =
                builder.save(
                    account.id,
                    account.with(name = AccountName.of("Same")),
                    clock.instant(),
                )

            // then
            saved shouldBe false
            rows.versionOf(account.id) shouldBe account.version + 1
        }
    }

    @Nested
    inner class `Its address` {
        @Test
        fun `find, lock and page read the account's address`() {
            // given
            val name = "Endereço ${UUID.randomUUID()}"
            val address = PublicAddress.of("e-${UUID.randomUUID().toString().take(8)}")
            val account = builder.anAccount(name = AccountName.of(name), address = address)
            val first = Cursor.encode("name", emptyMap(), listOf(name), UUID(0, 0))

            // when
            val found = builder.load(account.id)
            val locked = builder.lock(account.id)
            val paged = reader.page(PageRequest(first, 1, false)).items.single()

            // then
            found.address shouldBe address
            locked.address shouldBe address
            paged.id shouldBe account.id
            paged.address shouldBe address
        }

        @Test
        fun `find, lock and page read no address for an account without one`() {
            // given
            val name = "Sem endereço ${UUID.randomUUID()}"
            val account = builder.anAccount(name = AccountName.of(name))
            val first = Cursor.encode("name", emptyMap(), listOf(name), UUID(0, 0))

            // when
            val found = builder.load(account.id)
            val locked = builder.lock(account.id)
            val paged = reader.page(PageRequest(first, 1, false)).items.single()

            // then
            found.address shouldBe null
            locked.address shouldBe null
            paged.id shouldBe account.id
            paged.address shouldBe null
        }
    }

    @Nested
    inner class `Claiming an address` {
        @Test
        fun `writes the first address, claimed at the time given, keeping the version`() {
            // given
            val account = builder.anAccount()
            val address = anAddress()
            val locked = builder.lock(account.id).apply { claimAddress(address) }
            val now = clock.instant().plus(Duration.ofMinutes(5))

            // when
            val saved = builder.save(account.id, locked, now)

            // then
            saved shouldBe true
            builder.load(account.id).address shouldBe address
            rows.claimedAt(account.id) shouldBe now
            rows.versionOf(account.id) shouldBe account.version
            commands.changes(account.id).map { it.table }.last() shouldBe
                "account.public_address"
        }

        @Test
        fun `replaces the address in its row, freeing the old one`() {
            // given
            val old = anAddress()
            val account = builder.anAccount(address = old)
            val address = anAddress()
            val locked = builder.lock(account.id).apply { claimAddress(address) }

            // when
            builder.save(account.id, locked, clock.instant())

            // then
            rows.addressesIn(account.id)[account.id.value] shouldBe address.value
            val next = builder.anAccount(address = old)
            builder.load(next.id).address shouldBe old
        }

        @Test
        fun `refuses another account's address on the field address, as taken`() {
            // given
            val address = anAddress()
            builder.anAccount(address = address)
            val account = builder.anAccount()
            val locked = builder.lock(account.id).apply { claimAddress(address) }

            // when
            val refused =
                shouldThrow<Invalid> { builder.save(account.id, locked, clock.instant()) }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("address" to "account.address.taken")
            builder.load(account.id).address shouldBe null
        }
    }

    @Nested
    inner class `Its languages` {
        @Test
        fun `reads the languages by their position, not by when they were written`() {
            // given
            val name = "Línguas ${UUID.randomUUID()}"
            val account = builder.anAccount(name = AccountName.of(name))
            rows.rewriteLanguagesIn(account.id, listOf("pt" to 2, "en" to 1))
            val first = Cursor.encode("name", emptyMap(), listOf(name), UUID(0, 0))

            // when
            val found = builder.load(account.id)
            val paged = reader.page(PageRequest(first, 1, false)).items.single()

            // then
            found.languages.values shouldContainExactly listOf(Language.EN, Language.PT)
            paged.id shouldBe account.id
            paged.languages.values shouldContainExactly listOf(Language.EN, Language.PT)
        }

        @Test
        fun `replaces the language rows when they change, raising the version`() {
            // given
            val account = builder.anAccount()

            // when
            val saved =
                builder.save(
                    account.id,
                    account.with(languages = Languages.of(listOf(Language.EN, Language.PT))),
                    clock.instant(),
                )

            // then
            saved shouldBe true
            rows.versionOf(account.id) shouldBe account.version + 1
            builder.load(account.id).languages.values shouldContainExactly
                listOf(Language.EN, Language.PT)
        }
    }

    private fun anAddress() = PublicAddress.of("a-${UUID.randomUUID().toString().take(8)}")

    private fun Account.with(
        name: AccountName = this.name,
        whatsapp: PhoneNumber? = this.whatsapp,
        languages: Languages = this.languages,
    ) = Account(id, name, logo, whatsapp, products, address, languages, openedAt, version)
}
