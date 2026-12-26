package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.cellar.testing.WineRows
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@IntegrationTest
@SpringBootTest
@Import(
    TestDatabase::class,
    TestClock::class,
    AccountFixtures::class,
    CellarFixtures::class,
    CommandRows::class,
)
class WineTablesTest(
    private val accounts: AccountBuilder,
    private val builder: WineBuilder,
    private val rows: WineRows,
    private val commands: CommandRows,
) {
    private fun aWineWithEveryTable(account: AccountId) =
        builder.aWine(account, WineFacts(grapes = builder.grapes("Baga")))

    @Nested
    inner class Policies {
        @ParameterizedTest
        @ValueSource(strings = ["wine", "wine_grape"])
        fun `a transaction in an account sees only that account's rows`(table: String) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aWineWithEveryTable(mine)
            aWineWithEveryTable(theirs)

            // when
            val seen = rows.idsIn(mine, table)
            val seenByThem = rows.idsIn(theirs, table)

            // then
            seen.shouldNotBeEmpty()
            seen.intersect(seenByThem).shouldBeEmpty()
        }

        @ParameterizedTest
        @ValueSource(strings = ["wine", "wine_grape"])
        fun `a transaction in an account can't insert another account's row`(table: String) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aWineWithEveryTable(mine)
            val row = rows.idsIn(mine, table).first()

            // when
            val refused = shouldThrowAny { rows.copyIn(mine, table, row, theirs) }

            // then
            refused.reason shouldContain "row-level security"
        }

        @ParameterizedTest
        @ValueSource(strings = ["wine", "wine_grape"])
        fun `a transaction in an account can't change or delete another account's rows`(
            table: String,
        ) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aWineWithEveryTable(theirs)
            val theirRows = rows.idsIn(theirs, table)

            // when
            val changed = rows.changeIn(mine, table, theirRows)
            val deleted = rows.deleteIn(mine, table, theirRows)

            // then
            changed shouldBe 0
            deleted shouldBe 0
            rows.idsIn(theirs, table) shouldBe theirRows
        }
    }

    @Nested
    inner class `Moving and reading outside` {
        @ParameterizedTest
        @ValueSource(strings = ["wine", "wine_grape"])
        fun `a transaction in an account can't move its rows to another account`(table: String) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aWineWithEveryTable(mine)
            val myRows = rows.idsIn(mine, table)

            // when
            val refused = shouldThrowAny { rows.moveIn(mine, table, myRows, theirs) }

            // then
            refused.reason shouldContain "row-level security"
            rows.idsIn(mine, table) shouldBe myRows
        }

        @ParameterizedTest
        @ValueSource(strings = ["wine", "wine_grape"])
        fun `reading outside any account fails`(table: String) {
            // given
            aWineWithEveryTable(accounts.anAccount().id)

            // when
            val refused = shouldThrowAny { rows.countOutside(table) }

            // then
            refused.reason shouldContain "read outside any account"
        }
    }

    @Nested
    inner class `Across every account` {
        @Test
        fun `a transaction across every account sees every account's published wines, no draft`() {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            val published = rows.addWineIn(mine, status = "PUBLISHED")
            val theirPublished = rows.addWineIn(theirs, status = "PUBLISHED")
            val draft = rows.addWineIn(theirs)

            // when
            val seen = rows.idsEvery("wine")

            // then
            seen shouldContainAll listOf(published, theirPublished)
            seen shouldNotContain draft
        }

        @Test
        fun `a transaction across every account can't read a wine's grapes`() {
            // given
            aWineWithEveryTable(accounts.anAccount().id)

            // when
            val refused = shouldThrowAny { rows.idsEvery("wine_grape") }

            // then
            refused.reason shouldContain "read outside any account"
        }

        @Test
        fun `a transaction across every account can't change or delete a wine`() {
            // given
            val account = accounts.anAccount().id
            val wine = rows.addWineIn(account, status = "PUBLISHED")

            // when
            val changeRefused = shouldThrowAny { rows.changeEvery(setOf(wine)) }
            val deleteRefused = shouldThrowAny { rows.deleteEvery(setOf(wine)) }

            // then
            changeRefused.reason shouldContain "outside any account"
            deleteRefused.reason shouldContain "outside any account"
            rows.idsIn(account, "wine") shouldBe setOf(wine)
        }

        @Test
        fun `with app_admin, a transaction in an account can't change or delete another's wines`() {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            val wine = rows.addWineIn(theirs, status = "PUBLISHED")

            // when
            val (changed, deleted) = rows.changeAndDeleteAsAdminIn(mine, setOf(wine))

            // then
            changed shouldBe 0
            deleted shouldBe 0
            rows.idsIn(theirs, "wine") shouldBe setOf(wine)
        }
    }

    @Nested
    inner class History {
        @Test
        fun `records the wine and each of its grapes, under its account`() {
            // given
            val account = accounts.anAccount().id

            // when
            builder.aWine(account, WineFacts(grapes = builder.grapes("Baga", "Touriga Nacional")))

            // then
            commands
                .changes(account)
                .map { it.table }
                .filter { it.startsWith("cellar.") } shouldContainExactlyInAnyOrder
                listOf("cellar.wine", "cellar.wine_grape", "cellar.wine_grape")
        }
    }

    @Nested
    inner class Indexes {
        @Test
        fun `the wine list is read in order from its index`() {
            // given
            val account = accounts.anAccount().id

            // when
            val plan = rows.planOfPage(account, PageRequest(null, 20, false))

            // then
            plan shouldContain "wine_list_order"
            plan shouldNotContain "Sort"
        }

        @Test
        fun `the same wine's index holds producers in the neutral collation`() {
            // when
            val definition = rows.definitionOf("wine_same")

            // then
            definition shouldContain "(account_id, producer COLLATE cellar.\"primary\", vintage)"
        }
    }

    @Nested
    inner class Checks {
        @ParameterizedTest(name = "{3}")
        @CsvSource(
            "1799, , DRAFT, wine_vintage_check",
            ", -1, DRAFT, wine_alcohol_check",
            ", 251, DRAFT, wine_alcohol_check",
            ", , ARCHIVED, wine_status_check",
        )
        fun `the database refuses a vintage, alcohol or status out of bounds`(
            vintage: Int?,
            alcohol: Int?,
            status: String,
            constraint: String,
        ) {
            // given
            val account = accounts.anAccount().id

            // when
            val refused = shouldThrowAny { rows.addWineIn(account, vintage, alcohol, status) }

            // then
            refused.reason shouldContain constraint
        }

        @ParameterizedTest(name = "{2}")
        @CsvSource(
            "-1, Baga, wine_grape_position_check",
            "1, '', wine_grape_grape_check",
            "0, Touriga Nacional, wine_grape_position_key",
        )
        fun `the database refuses a grape's position or text out of bounds`(
            position: Int,
            grape: String,
            constraint: String,
        ) {
            // given
            val account = accounts.anAccount().id
            val wine = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga"))).listing.id

            // when
            val refused = shouldThrowAny { rows.addGrapeIn(account, wine, position, grape) }

            // then
            refused.reason shouldContain constraint
        }

        @ParameterizedTest
        @ValueSource(strings = ["baga", "BAGA", "Bagá"])
        fun `the database refuses a grape another of the wine's holds, case and accents ignored`(
            grape: String,
        ) {
            // given
            val account = accounts.anAccount().id
            val wine = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga"))).listing.id

            // when
            val refused = shouldThrowAny { rows.addGrapeIn(account, wine, 1, grape) }

            // then
            refused.reason shouldContain "wine_grape_grape_key"
        }

        @Test
        fun `deleting a wine deletes its grapes`() {
            // given
            val account = accounts.anAccount().id
            val wine = aWineWithEveryTable(account).listing.id

            // when
            rows.deleteIn(account, "wine", setOf(wine.value))

            // then
            rows.idsIn(account, "wine_grape").shouldBeEmpty()
        }
    }

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
