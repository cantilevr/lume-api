package com.lumeserve.api.listing.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.listing.testing.ListingBuilder
import com.lumeserve.api.listing.testing.ListingFixtures
import com.lumeserve.api.listing.testing.ListingRows
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.PT
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(
    TestDatabase::class,
    TestClock::class,
    AccountFixtures::class,
    ListingFixtures::class,
    CommandRows::class,
)
class ListingTablesTest(
    private val accounts: AccountBuilder,
    private val builder: ListingBuilder,
    private val rows: ListingRows,
    private val commands: CommandRows,
) {
    private fun aListingWithEveryTable(account: AccountId) =
        builder.aListing(
            account,
            offers = listOf(builder.anOffer(label = builder.aText(PT to "Copo"))),
        )

    @Nested
    inner class Policies {
        @ParameterizedTest
        @ValueSource(strings = ["listing", "offer", "text", "translation"])
        fun `a transaction in an account sees only that account's rows`(table: String) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aListingWithEveryTable(mine)
            aListingWithEveryTable(theirs)

            // when
            val seen = rows.idsIn(mine, table)
            val seenByThem = rows.idsIn(theirs, table)

            // then
            seen.shouldNotBeEmpty()
            seen.intersect(seenByThem).shouldBeEmpty()
        }

        @ParameterizedTest
        @ValueSource(strings = ["listing", "offer", "text", "translation"])
        fun `a transaction in an account can't insert another account's row`(table: String) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aListingWithEveryTable(mine)
            val row = rows.idsIn(mine, table).first()

            // when
            val refused = shouldThrowAny { rows.copyIn(mine, table, row, theirs) }

            // then
            refused.reason shouldContain "row-level security"
        }

        @ParameterizedTest
        @ValueSource(strings = ["listing", "offer", "text", "translation"])
        fun `a transaction in an account can't change or delete another account's rows`(
            table: String,
        ) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aListingWithEveryTable(theirs)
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
        @ValueSource(strings = ["listing", "offer", "text", "translation"])
        fun `a transaction in an account can't move its rows to another account`(table: String) {
            // given
            val mine = accounts.anAccount().id
            val theirs = accounts.anAccount().id
            aListingWithEveryTable(mine)
            val myRows = rows.idsIn(mine, table)

            // when
            val refused = shouldThrowAny { rows.moveIn(mine, table, myRows, theirs) }

            // then
            refused.reason shouldContain "row-level security"
            rows.idsIn(mine, table) shouldBe myRows
        }

        @ParameterizedTest
        @ValueSource(strings = ["listing", "offer", "text", "translation"])
        fun `reading outside any account fails`(table: String) {
            // given
            aListingWithEveryTable(accounts.anAccount().id)

            // when
            val refused = shouldThrowAny { rows.countOutside(table) }

            // then
            refused.reason shouldContain "read outside any account"
        }
    }

    @Nested
    inner class History {
        @Test
        fun `records every row a listing writes, under its account`() {
            // given
            val account = accounts.anAccount().id

            // when
            aListingWithEveryTable(account)

            // then
            val tables =
                commands
                    .changes(
                        account,
                    ).map { it.table }
                    .filter { it.startsWith("listing.") }
            tables shouldContainExactlyInAnyOrder
                listOf(
                    "listing.text",
                    "listing.translation",
                    "listing.listing",
                    "listing.text",
                    "listing.translation",
                    "listing.offer",
                )
        }
    }

    @Nested
    inner class Offers {
        @Suppress("LongParameterList")
        @ParameterizedTest(name = "{5}")
        @CsvSource(
            "750, , 1, 1250, EUR, offer_quantity_check",
            ", ML, 1, 1250, EUR, offer_quantity_check",
            "0, ML, 1, 1250, EUR, offer_quantity_amount_check",
            "750, L, 1, 1250, EUR, offer_quantity_unit_check",
            "750, ML, 0, 1250, EUR, offer_units_check",
            "750, ML, 1, 0, EUR, offer_price_cents_check",
            "750, ML, 1, 1250, USD, offer_price_currency_check",
        )
        fun `the database refuses an offer's quantity, units, price or currency out of bounds`(
            amount: Int?,
            unit: String?,
            units: Int,
            cents: Long,
            currency: String,
            constraint: String,
        ) {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account, offers = emptyList())

            // when
            val refused =
                shouldThrowAny {
                    rows.addOfferIn(
                        account,
                        listing.id,
                        0,
                        amount to unit,
                        units,
                        cents to currency,
                    )
                }

            // then
            refused.reason shouldContain constraint
        }

        @Test
        fun `the database refuses two offers at one position`() {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account)

            // when
            val refused =
                shouldThrowAny {
                    rows.addOfferIn(
                        account,
                        listing.id,
                        0,
                        750 to "ML",
                        6,
                        6000L to "EUR",
                    )
                }

            // then
            refused.reason shouldContain "offer_position_key"
            rows.idsIn(account, "offer") shouldHaveSize 1
        }
    }

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
