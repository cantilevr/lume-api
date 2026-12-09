package com.lumeserve.api.listing.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.testing.ListingBuilder
import com.lumeserve.api.listing.testing.ListingFixtures
import com.lumeserve.api.listing.testing.ListingRows
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@SpringBootTest
@Import(
    TestDatabase::class,
    TestClock::class,
    AccountFixtures::class,
    ListingFixtures::class,
    CommandRows::class,
)
class ListingRepositoryTest(
    private val accounts: AccountBuilder,
    private val builder: ListingBuilder,
    private val rows: ListingRows,
) {
    @Nested
    inner class Find {
        @Test
        fun `reads a listing back with its texts and offers, every translation included`() {
            // given
            val account = accounts.anAccount(languages = BOTH).id
            val listing =
                builder.aListing(
                    account,
                    languages = BOTH,
                    name = builder.aText(PT to "Quinta do Vale", EN to "Valley Estate"),
                    description = builder.aText(PT to "Encorpado", EN to "Full-bodied"),
                    offers =
                        listOf(
                            builder.anOffer(cents = 1800),
                            builder.anOffer(
                                label = builder.aText(PT to "Copo", EN to "Glass"),
                                volumeMl = 150,
                                cents = 450,
                            ),
                            builder.anOffer(
                                label = builder.aText(PT to "Meia dose"),
                                volumeMl = null,
                                units = 2,
                            ),
                        ),
                )

            // when
            val found = builder.load(account, listing.id)

            // then
            found.shouldNotBeNull() shouldBeTheSameAs listing
        }

        @Test
        fun `reads a listing with no name, description or offers`() {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account, name = null, offers = emptyList())

            // when
            val found = builder.load(account, listing.id)

            // then
            found.shouldNotBeNull() shouldBeTheSameAs listing
        }

        @Test
        fun `doesn't find another account's listing`() {
            // given
            val theirs = builder.aListing(accounts.anAccount().id)
            val mine = accounts.anAccount().id

            // when
            val found = builder.load(mine, theirs.id)

            // then
            found.shouldBeNull()
        }

        @Test
        fun `reads the offers by their ids, in the seller's order`() {
            // given
            val account = accounts.anAccount().id
            val offers = (1..4).map { builder.anOffer(units = it) }.reversed()
            val listing = builder.aListing(account, offers = offers)

            // when
            val found = builder.load(account, listing.id)

            // then
            found.shouldNotBeNull().offers.map { it.id } shouldContainExactly offers.map { it.id }
        }

        @Test
        fun `reads the offers by position, whatever order they were written in`() {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account, offers = emptyList())
            val written =
                listOf(2, 0, 1).associateWith {
                    rows.addOfferIn(
                        account,
                        listing.id,
                        it,
                        750 to "ML",
                        it + 1,
                        1250L to "EUR",
                    )
                }

            // when
            val found = builder.load(account, listing.id)

            // then
            found.shouldNotBeNull().offers.map { it.id.value } shouldContainExactly
                listOf(0, 1, 2).map { written.getValue(it) }
        }
    }

    @Nested
    inner class FindAll {
        @Test
        fun `answers the listings in the order asked`() {
            // given
            val account = accounts.anAccount().id
            val first = builder.aListing(account)
            val second = builder.aListing(account)
            val third = builder.aListing(account)

            // when
            val found = builder.loadAll(account, listOf(third.id, first.id, second.id))

            // then
            found.map { it.id } shouldContainExactly listOf(third.id, first.id, second.id)
        }

        @Test
        fun `skips an id with no listing in the account`() {
            // given
            val account = accounts.anAccount().id
            val mine = builder.aListing(account)
            val theirs = builder.aListing(accounts.anAccount().id)
            val missing = ListingId(UUID.randomUUID())

            // when
            val found = builder.loadAll(account, listOf(missing, theirs.id, mine.id))

            // then
            found.map { it.id } shouldContainExactly listOf(mine.id)
        }

        @Test
        fun `answers none for no ids`() {
            // given
            val account = accounts.anAccount().id

            // when
            val found = builder.loadAll(account, emptyList())

            // then
            found.shouldBeEmpty()
        }
    }

    private companion object {
        val BOTH = Languages.of(listOf(PT, EN))
    }

    private infix fun Listing.shouldBeTheSameAs(expected: Listing) {
        id shouldBe expected.id
        account shouldBe expected.account
        name shouldBe expected.name
        description shouldBe expected.description
        photo shouldBe expected.photo
        offers shouldBe expected.offers
        createdAt shouldBe expected.createdAt
        version shouldBe expected.version
    }
}
