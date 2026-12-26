package com.lumeserve.api.account.internal.adapter.persistence

import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, AccountFixtures::class, CommandRows::class)
class AccountTablesTest(
    private val builder: AccountBuilder,
    private val rows: AccountRows,
    private val commands: CommandRows,
) {
    @Nested
    inner class Policies {
        @Test
        fun `a transaction in an account sees only that account's row`() {
            // given
            val mine = builder.anAccount()
            builder.anAccount()

            // when
            val seen = rows.idsIn(mine.id)

            // then
            seen shouldContainExactly listOf(mine.id.value)
        }

        @Test
        fun `reading outside any account fails`() {
            // given
            builder.anAccount()

            // when
            val refused = shouldThrowAny { rows.countOutside() }

            // then
            refused.reason shouldContain "read outside any account"
        }

        @Test
        fun `a transaction across every account sees every row`() {
            // given
            val first = builder.anAccount()
            val second = builder.anAccount()

            // when
            val seen = rows.idsEvery()

            // then
            seen shouldContainAll listOf(first.id.value, second.id.value)
        }

        @Test
        fun `a transaction across every account can't write`() {
            // given
            val account = builder.anAccount()

            // when
            val refused = shouldThrowAny { rows.renameEvery(account.id, "Renamed") }

            // then
            refused.reason shouldContain "outside any account"
        }

        @Test
        fun `a transaction in an account can't insert another account's row`() {
            // given
            val mine = builder.anAccount()

            // when
            val refused = shouldThrowAny { rows.insertIn(mine.id, AccountId(UUID.randomUUID())) }

            // then
            refused.reason shouldContain "row-level security"
        }

        @Test
        fun `a transaction in an account can't delete another account's row`() {
            // given
            val mine = builder.anAccount()
            val theirs = builder.anAccount()

            // when
            val deleted = rows.deleteIn(mine.id, theirs.id)

            // then
            deleted shouldBe 0
            rows.idsIn(theirs.id) shouldContainExactly listOf(theirs.id.value)
        }

        @Test
        fun `a transaction in an account can't move its row to another account`() {
            // given
            val mine = builder.anAccount()

            // when
            val refused = shouldThrowAny { rows.moveIn(mine.id, AccountId(UUID.randomUUID())) }

            // then
            refused.reason shouldContain "row-level security"
        }

        @Test
        fun `a transaction in an account can't change another account's row`() {
            // given
            val mine = builder.anAccount()
            val theirs = builder.anAccount()

            // when
            val changed = rows.renameIn(mine.id, theirs.id, "Renamed")

            // then
            changed shouldBe 0
        }
    }

    @Nested
    inner class `Product policies` {
        @Test
        fun `a transaction in an account sees only that account's products`() {
            // given
            val mine = builder.anAccount(products = setOf(Module.MENU))
            builder.anAccount(products = setOf(Module.CELLAR))

            // when
            val seen = rows.productAccountsIn(mine.id)

            // then
            seen shouldContainExactly setOf(mine.id.value)
        }

        @Test
        fun `reading products outside any account fails`() {
            // given
            builder.anAccount(products = setOf(Module.MENU))

            // when
            val refused = shouldThrowAny { rows.countProductsOutside() }

            // then
            refused.reason shouldContain "read outside any account"
        }

        @Test
        fun `a transaction across every account sees every account's products`() {
            // given
            val first = builder.anAccount(products = setOf(Module.MENU))
            val second = builder.anAccount(products = setOf(Module.CELLAR, Module.MENU))

            // when
            val seen = rows.productsEvery()

            // then
            seen[first.id.value] shouldContainExactlyInAnyOrder listOf("menu")
            seen[second.id.value] shouldContainExactlyInAnyOrder listOf("cellar", "menu")
        }

        @Test
        fun `a transaction across every account can't delete products`() {
            // given
            val account = builder.anAccount(products = setOf(Module.MENU))

            // when
            val refused = shouldThrowAny { rows.deleteProductsEvery(account.id) }

            // then
            refused.reason shouldContain "outside any account"
            rows.productAccountsIn(account.id) shouldContainExactly setOf(account.id.value)
        }

        @Test
        fun `with app_admin, a transaction in an account can't take another's products`() {
            // given
            val mine = builder.anAccount()
            val theirs = builder.anAccount(products = setOf(Module.CELLAR))

            // when
            val taken = rows.takeProductsAsAdminIn(mine.id, theirs.id)

            // then
            taken shouldBe 0
            rows.productAccountsIn(theirs.id) shouldContainExactly setOf(theirs.id.value)
        }

        @Test
        fun `a transaction in an account can't insert another account's products`() {
            // given
            val mine = builder.anAccount()
            val theirs = builder.anAccount()

            // when
            val refused = shouldThrowAny { rows.insertProductIn(mine.id, theirs.id) }

            // then
            refused.reason shouldContain "row-level security"
        }
    }

    @Nested
    inner class PublicAddresses {
        @Test
        fun `a transaction in an account reads every account's address`() {
            // given
            val mine = builder.anAccount(address = anAddress())
            val theirs = builder.anAccount(address = anAddress())

            // when
            val seen = rows.addressesIn(mine.id)

            // then
            seen[theirs.id.value] shouldBe theirs.address?.value
        }

        @Test
        fun `a transaction in an account can't claim an address for another account`() {
            // given
            val mine = builder.anAccount()
            val theirs = builder.anAccount()

            // when
            val refused =
                shouldThrowAny { rows.insertAddressIn(mine.id, theirs.id, anAddress().value) }

            // then
            refused.reason shouldContain "row-level security"
        }

        @Test
        fun `an address is unique across lume`() {
            // given
            val taken = checkNotNull(builder.anAccount(address = anAddress()).address)
            val account = builder.anAccount()

            // when
            val refused =
                shouldThrowAny { rows.insertAddressIn(account.id, account.id, taken.value) }

            // then
            refused.reason shouldContain "public_address_address_key"
        }

        @Test
        fun `an account has one address`() {
            // given
            val account = builder.anAccount(address = anAddress())

            // when
            val refused =
                shouldThrowAny { rows.insertAddressIn(account.id, account.id, anAddress().value) }

            // then
            refused.reason shouldContain "public_address_account_id_key"
        }

        private fun anAddress() = PublicAddress.of("a-${UUID.randomUUID().toString().take(8)}")
    }

    @Nested
    inner class Indexes {
        @Test
        fun `the list of every account is read in order from its index`() {
            // when
            val plan = rows.planOfPage(PageRequest(null, 20, false))

            // then
            plan shouldContain "account_by_name"
        }
    }

    @Nested
    inner class History {
        @Test
        fun `records the account's address under the account`() {
            // when
            val account =
                builder.anAccount(
                    address = PublicAddress.of("h-${UUID.randomUUID().toString().take(8)}"),
                )

            // then
            commands.changes(account.id).map { it.table } shouldContainAll
                listOf("account.public_address")
        }

        @Test
        fun `records the account's row, its products' and its languages' under the account`() {
            // when
            val account = builder.anAccount(products = setOf(Module.CELLAR))

            // then
            commands.changes(account.id).map { it.table } shouldContainExactly
                listOf("account.account", "account.account_product", "account.account_language")
            commands.changes(account.id).first().row shouldBe account.id.value
        }
    }

    @Nested
    inner class Products {
        @Test
        fun `the check constraint lists exactly the products in Module`() {
            // when
            val definition = rows.productConstraint()

            // then
            Regex("""'([a-z-]+)'""").findAll(definition).map { it.groupValues[1] }.toSet() shouldBe
                Module.entries
                    .filter { it.isProduct }
                    .map { it.key }
                    .toSet()
        }
    }

    @Nested
    inner class Languages {
        @Test
        fun `an account opens with Portuguese alone, as its first language`() {
            // when
            val account = builder.anAccount()

            // then
            rows.languagesIn(account.id) shouldContainExactly listOf("pt")
        }

        @ParameterizedTest(name = "{0} at {1}")
        @CsvSource(
            "pt, 2, account_language_account_id_language_key",
            "en, 1, account_language_account_id_position_key",
            "en, 3, account_language_position_check",
            "fr, 2, account_language_language_check",
        )
        fun `the database refuses a language twice, one other than pt or en, or a third`(
            language: String,
            position: Int,
            constraint: String,
        ) {
            // given
            val account = builder.anAccount()

            // when
            val refused =
                shouldThrowAny { rows.addLanguageIn(account.id, account.id, language, position) }

            // then
            refused.reason shouldContain constraint
        }

        @Test
        fun `a transaction in an account can't add a language to another account`() {
            // given
            val mine = builder.anAccount()
            val theirs = builder.anAccount()

            // when
            val refused = shouldThrowAny { rows.addLanguageIn(mine.id, theirs.id, "en", 2) }

            // then
            refused.reason shouldContain "row-level security"
        }
    }

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
