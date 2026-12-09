package com.lumeserve.api.account.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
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
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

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
    inner class History {
        @Test
        fun `records the account's row and its products' rows under the account`() {
            // when
            val account = builder.anAccount(products = setOf(Module.CELLAR))

            // then
            commands.changes(account.id).map { it.table } shouldContainExactly
                listOf("account.account", "account.account_product")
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
        fun `an account opened without languages has Portuguese alone`() {
            // given
            val account = AccountId(UUID.randomUUID())

            // when
            rows.openIn(account, languages = null)

            // then
            rows.languagesIn(account) shouldContainExactly listOf("pt")
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource(
            "com.lumeserve.api.account.internal.adapter.persistence.AccountTablesTest#refusedLanguages",
        )
        fun `the database refuses languages that aren't one or two of pt and en, each once`(
            languages: String,
        ) {
            // when
            val refused = shouldThrowAny { rows.openIn(AccountId(UUID.randomUUID()), languages) }

            // then
            refused.reason shouldContain "account_languages_check"
        }
    }

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()

    companion object {
        @JvmStatic
        fun refusedLanguages(): List<String> =
            listOf(
                "{}",
                "{pt,pt}",
                "{fr}",
                "{pt,en,pt}",
                "{pt,NULL}",
                "{{pt},{en}}",
                "[0:1]={pt,pt}",
            )
    }
}
