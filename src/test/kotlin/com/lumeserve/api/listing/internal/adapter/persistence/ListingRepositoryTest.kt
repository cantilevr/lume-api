package com.lumeserve.api.listing.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.listing.internal.core.application.service.ListingReader
import com.lumeserve.api.listing.internal.core.domain.EditedOffer
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.ListingEdit
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.TranslatedText
import com.lumeserve.api.listing.testing.ListingBuilder
import com.lumeserve.api.listing.testing.ListingFixtures
import com.lumeserve.api.listing.testing.ListingRows
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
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
    private val commands: CommandRows,
    private val reader: ListingReader,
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

    @Nested
    inner class Update {
        @Test
        fun `writes the texts and the offers as a set, and raises the version`() {
            // given
            val account = accounts.anAccount(languages = BOTH).id
            val first = builder.anOffer(cents = 1800)
            val second = builder.anOffer(label = builder.aText(PT to "Copo"), volumeMl = 150)
            val third = builder.anOffer(label = builder.aText(PT to "Meia"), volumeMl = 375)
            val listing =
                builder.aListing(
                    account,
                    offers = listOf(first, second, third),
                    languages = BOTH,
                )
            val added = builder.anOffer(label = builder.aText(EN to "Magnum"), volumeMl = 1500)
            listing.change(
                ListingEdit(
                    builder.aText(PT to "Quinta Nova", EN to "New Estate"),
                    builder.aText(PT to "Seco"),
                    listOf(
                        EditedOffer.Kept(same(third, cents = 900)),
                        EditedOffer.Added(added),
                        EditedOffer.Kept(same(first)),
                    ),
                ),
                BOTH,
            )

            // when
            val saved = builder.save(account, listing)

            // then
            saved shouldBe true
            val found = builder.load(account, listing.id).shouldNotBeNull()
            found.name shouldBe listing.name
            found.description shouldBe listing.description
            found.offers shouldContainExactly listing.offers
            found.offers.map { it.id } shouldContainExactly listOf(third.id, added.id, first.id)
            found.version shouldBe listing.version + 1
        }

        @Test
        fun `deletes a text set to none, and a dropped offer with its label`() {
            // given
            val account = accounts.anAccount().id
            val label = builder.aText(PT to "Copo")
            val kept = builder.anOffer()
            val dropped = builder.anOffer(label = label, volumeMl = 150)
            val listing =
                builder.aListing(
                    account,
                    description = builder.aText(PT to "Seco"),
                    offers = listOf(kept, dropped),
                )
            val description = checkNotNull(listing.description)
            listing.change(
                ListingEdit(listing.name, null, listOf(EditedOffer.Kept(kept))),
                Languages.DEFAULT,
            )

            // when
            builder.save(account, listing)

            // then
            val texts = rows.idsIn(account, "text")
            texts shouldBe setOf(checkNotNull(listing.name).id.value)
            (description.id.value in texts) shouldBe false
            (label.id.value in texts) shouldBe false
            rows.idsIn(account, "offer") shouldBe setOf(kept.id.value)
        }

        @Test
        fun `writes the photo set`() {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account)
            val key = aPhotoKey()
            listing.changePhoto(key)

            // when
            builder.save(account, listing)

            // then
            builder.load(account, listing.id).shouldNotBeNull().photo shouldBe key
        }

        @Test
        fun `clears the photo removed`() {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account, photo = aPhotoKey())
            listing.removePhoto()

            // when
            builder.save(account, listing)

            // then
            builder
                .load(account, listing.id)
                .shouldNotBeNull()
                .photo
                .shouldBeNull()
        }

        private fun aPhotoKey() = FileKey("accounts/a/listing/${UUID.randomUUID()}.png")

        @Test
        fun `answers false, writing nothing, when the version moved on`() {
            // given
            val account = accounts.anAccount().id
            val listing = builder.aListing(account)
            val stale = builder.load(account, listing.id).shouldNotBeNull()
            listing.rename(builder.aText(PT to "Primeiro"), Languages.DEFAULT)
            builder.save(account, listing)
            stale.rename(builder.aText(PT to "Segundo"), Languages.DEFAULT)

            // when
            val saved = builder.save(account, stale)

            // then
            saved shouldBe false
            val found = builder.load(account, listing.id).shouldNotBeNull()
            found.name?.values shouldBe mapOf(PT to "Primeiro")
            found.offers shouldBe listing.offers
            found.version shouldBe listing.version + 1
        }
    }

    @Nested
    inner class UpdateWritesOnlyWhatChanged {
        @Test
        fun `writes the listing's row and the one offer that changed, and nothing else`() {
            // given
            val account = accounts.anAccount().id
            val offers =
                (1..3).map {
                    builder.anOffer(
                        units = it,
                        label =
                            builder.aText(PT to "Caixa $it"),
                    )
                }
            val listing =
                builder.aListing(
                    account,
                    description = builder.aText(PT to "Seco"),
                    offers = offers,
                )
            listing.changeOffers(
                offers.map { EditedOffer.Kept(if (it == offers[1]) same(it, cents = 990) else it) },
                Languages.DEFAULT,
            )
            val before = commands.changes(account).size

            // when
            builder.save(account, listing)

            // then
            commands.changes(account).drop(before).map { it.table to it.row } shouldContainExactly
                listOf("listing.listing" to listing.id.value, "listing.offer" to offers[1].id.value)
        }

        @Test
        fun `adds, clears and hides a kept offer's label`() {
            // given
            val account = accounts.anAccount(languages = BOTH).id
            val bare = builder.anOffer(units = 1)
            val hidden =
                builder.anOffer(
                    units = 2,
                    label =
                        builder.aText(
                            PT to "Copo",
                            EN to "Glass",
                        ),
                )
            val cleared = builder.anOffer(units = 3, label = builder.aText(PT to "Meia"))
            val listing =
                builder.aListing(
                    account,
                    offers = listOf(bare, hidden, cleared),
                    languages = BOTH,
                )
            val label = builder.aText(PT to "Garrafa")
            listing.changeOffers(
                listOf(
                    EditedOffer.Kept(same(bare, label = label)),
                    EditedOffer.Kept(same(hidden, label = null)),
                    EditedOffer.Kept(same(cleared, label = null)),
                ),
                Languages.DEFAULT,
            )

            // when
            builder.save(account, listing)

            // then
            val found = builder.load(account, listing.id).shouldNotBeNull()
            found.offers shouldContainExactly listing.offers
            found.offers.map { it.label?.values } shouldContainExactly
                listOf(mapOf(PT to "Garrafa"), mapOf(EN to "Glass"), null)
            rows.idsIn(account, "text") shouldBe
                setOfNotNull(listing.name?.id?.value, label.id.value, hidden.label?.id?.value)
        }
    }

    @Nested
    inner class PhotoKeys {
        @Test
        fun `answers the account's listings' photos, once each, and no other account's`() {
            // given
            val account = accounts.anAccount().id
            val photo = FileKey("accounts/$account/listing/${UUID.randomUUID()}.png")
            val other = FileKey("accounts/$account/listing/${UUID.randomUUID()}.png")
            builder.aListing(account, photo = photo)
            builder.aListing(account, photo = photo)
            builder.aListing(account, photo = other)
            builder.aListing(account)
            val elsewhere = accounts.anAccount().id
            builder.aListing(elsewhere, photo = FileKey("accounts/$elsewhere/listing/x.png"))

            // when
            val keys = reader.photosInUse(account)

            // then
            keys shouldBe setOf(photo, other)
        }
    }

    @Nested
    inner class NameOnlyIn {
        @Test
        fun `answers the listings whose name has no translation outside the languages given`() {
            // given
            val account = accounts.anAccount(languages = BOTH).id
            val english =
                builder.aListing(
                    account,
                    name = builder.aText(EN to "Valley"),
                    languages = BOTH,
                )
            builder.aListing(
                account,
                name = builder.aText(PT to "Vale", EN to "Valley"),
                languages = BOTH,
            )
            builder.aListing(account, name = builder.aText(PT to "Vale"), languages = BOTH)
            builder.aListing(account, name = null, languages = BOTH)
            builder.aListing(
                account,
                name = builder.aText(PT to "Vale"),
                description = builder.aText(EN to "Dry"),
                languages = BOTH,
            )

            // when
            val found = reader.nameOnlyIn(account, Languages.of(listOf(EN)))

            // then
            found shouldContainExactly listOf(english.id)
        }

        @Test
        fun `answers every named listing when given each language its names use`() {
            // given
            val account = accounts.anAccount(languages = BOTH).id
            val english =
                builder.aListing(
                    account,
                    name = builder.aText(EN to "Valley"),
                    languages = BOTH,
                )
            val both =
                builder.aListing(
                    account,
                    name = builder.aText(PT to "Vale", EN to "Valley"),
                    languages = BOTH,
                )
            builder.aListing(account, name = null, languages = BOTH)

            // when
            val found = reader.nameOnlyIn(account, BOTH)

            // then
            found shouldContainExactlyInAnyOrder listOf(english.id, both.id)
        }

        @Test
        fun `answers no other account's listing`() {
            // given
            val account = accounts.anAccount().id
            val mine = builder.aListing(account)
            builder.aListing(accounts.anAccount().id)

            // when
            val found = reader.nameOnlyIn(account, Languages.DEFAULT)

            // then
            found shouldContainExactly listOf(mine.id)
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `deletes the listing, its offers and every text it owns`() {
            // given
            val account = accounts.anAccount().id
            val listing =
                builder.aListing(
                    account,
                    description = builder.aText(PT to "Seco"),
                    offers = listOf(builder.anOffer(label = builder.aText(PT to "Copo"))),
                )

            // when
            builder.delete(account, listing)

            // then
            builder.load(account, listing.id).shouldBeNull()
            rows.idsIn(account, "offer").shouldBeEmpty()
            rows.idsIn(account, "text").shouldBeEmpty()
            rows.idsIn(account, "translation").shouldBeEmpty()
        }
    }

    private fun same(
        offer: Offer,
        cents: Long = offer.price.cents,
        label: TranslatedText? = offer.label,
    ): Offer = Offer.of(offer.id, label, offer.quantity, offer.units, Money.euros(cents))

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
