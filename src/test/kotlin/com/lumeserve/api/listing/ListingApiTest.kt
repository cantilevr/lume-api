package com.lumeserve.api.listing

import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.listing.testing.ListingBuilder
import com.lumeserve.api.listing.testing.ListingFixtures
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileStore
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(
    TestDatabase::class,
    TestClock::class,
    AccountFixtures::class,
    ListingFixtures::class,
    CommandRows::class,
)
class ListingApiTest(
    private val api: ListingApi,
    private val calls: InCommand,
    private val builder: ListingBuilder,
    private val files: FileStore,
) {
    @Nested
    inner class Create {
        @Test
        fun `makes the listing with its texts and offers, in the seller's order`() {
            // given
            val account = anAccount()
            val listing =
                NewListing(
                    name = text(PT to "Quinta do Vale", EN to "Valley Estate"),
                    description = text(PT to "Encorpado"),
                    offers =
                        listOf(
                            anOffer(cents = 1800),
                            anOffer(volumeMl = 150, cents = 450),
                            anOffer(volumeMl = null, units = 2),
                        ),
                )

            // when
            val created = create(account, listing, BOTH)

            // then
            created.name shouldBe listing.name
            created.description shouldBe listing.description
            created.photoUrl.shouldBeNull()
            created.offers.map { NewOffer(it.quantity, it.units, it.price) } shouldContainExactly
                listing.offers
            api.get(account, created.id) shouldBe created
        }

        @Test
        fun `makes a listing with no name, description or offers`() {
            // given
            val account = anAccount()

            // when
            val created = create(account, NewListing(null, null, emptyList()))

            // then
            api.get(account, created.id) shouldBe
                ListingDetails(created.id, null, null, null, emptyList())
        }

        @Test
        fun `writes in the caller's transaction, so it's undone with it`() {
            // given
            val account = anAccount()
            var created: ListingId? = null

            // when
            shouldThrowAny {
                calls.inAccount(account) {
                    created = api.create(account, aListing(), Languages.DEFAULT).id
                    error("the caller fails after creating")
                }
            }

            // then
            val id = checkNotNull(created)
            shouldThrow<NotFound> { api.get(account, id) }
        }

        @Test
        fun `refuses a text in a language the account lacks, on that language's field`() {
            // given
            val account = anAccount()
            val listing =
                NewListing(
                    name = text(PT to "Tinto", EN to "Red"),
                    description = null,
                    offers = listOf(anOffer()),
                )

            // when
            val refused = shouldThrow<Invalid> { create(account, listing) }

            // then
            refused.errors shouldContainExactly listOf(unused("name.en", EN))
        }

        @Test
        fun `refuses an offer's units and price as the domain does, each on its field`() {
            // given
            val account = anAccount()
            val listing =
                NewListing(
                    name = text(PT to "Tinto"),
                    description = null,
                    offers = listOf(anOffer(units = 0), anOffer(volumeMl = 150, cents = 0)),
                )

            // when
            val refused = shouldThrow<Invalid> { create(account, listing) }

            // then
            refused.errors shouldContainExactly
                listOf(
                    FieldError("offers[0].units", ErrorCode(ListingErrors.OFFER_UNITS_INVALID)),
                    FieldError("offers[1].price", ErrorCode(ListingErrors.OFFER_PRICE_INVALID)),
                )
        }

        @Test
        fun `refuses a text longer than the domain takes, on its language's field`() {
            // given
            val account = anAccount()
            val listing =
                NewListing(
                    name = text(PT to "a".repeat(121), max = 200),
                    description = null,
                    offers = listOf(anOffer()),
                )

            // when
            val refused = shouldThrow<Invalid> { create(account, listing) }

            // then
            refused.errors shouldContainExactly
                listOf(
                    FieldError(
                        "name.pt",
                        ErrorCode(ListingErrors.NAME_TOO_LONG),
                        mapOf("max" to 120),
                    ),
                )
        }

        @Test
        fun `refuses two offers alike, and more than 20, on the offers`() {
            // given
            val account = anAccount()
            val alike = NewListing(null, null, listOf(anOffer(), anOffer()))
            val tooMany = NewListing(null, null, (1..21).map { anOffer(volumeMl = it) })

            // when
            val twice = shouldThrow<Invalid> { create(account, alike) }
            val over = shouldThrow<Invalid> { create(account, tooMany) }

            // then
            twice.errors shouldContainExactly
                listOf(FieldError("offers", ErrorCode(ListingErrors.OFFER_DUPLICATE)))
            over.errors shouldContainExactly
                listOf(
                    FieldError(
                        "offers",
                        ErrorCode(ListingErrors.OFFERS_TOO_MANY),
                        mapOf("max" to 20),
                    ),
                )
        }
    }

    @Nested
    inner class Get {
        @Test
        fun `refuses another account's listing as not found`() {
            // given
            val listing = create(anAccount(), aListing())

            // when
            val refused = shouldThrow<NotFound> { api.get(anAccount(), listing.id) }

            // then
            refused.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }

        @Test
        fun `refuses a listing that doesn't exist as not found`() {
            // when
            val refused =
                shouldThrow<NotFound> { api.get(anAccount(), ListingId(UUID.randomUUID())) }

            // then
            refused.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }
    }

    @Nested
    inner class GetAll {
        @Test
        fun `answers the listings in the order asked`() {
            // given
            val account = anAccount()
            val first = create(account, aListing())
            val second = create(account, aListing())
            val third = create(account, aListing())

            // when
            val found = api.getAll(account, listOf(third.id, first.id, second.id))

            // then
            found shouldContainExactly listOf(third, first, second)
        }

        @Test
        fun `fails loudly on an id with no listing in the account`() {
            // given
            val account = anAccount()
            val mine = create(account, aListing())
            val theirs = create(anAccount(), aListing())

            // when
            val failed =
                shouldThrow<IllegalStateException> {
                    api.getAll(
                        account,
                        listOf(mine.id, theirs.id),
                    )
                }

            // then
            failed.message shouldBe "$account has no listing for [${theirs.id}]"
        }
    }

    @Nested
    inner class NameOnlyIn {
        @Test
        fun `answers those named in English alone, not also in Portuguese or with no name`() {
            // given
            val account = anAccount()
            val english = create(account, named(text(EN to "Valley Estate")), BOTH)
            create(account, named(text(PT to "Quinta do Vale", EN to "Valley Estate")), BOTH)
            create(account, named(text(PT to "Quinta do Vale")), BOTH)
            create(account, named(null), BOTH)

            // when
            val found = api.nameOnlyIn(account, Languages.of(listOf(EN)))

            // then
            found shouldContainExactly listOf(english.id)
        }

        @Test
        fun `answers only the account's listings`() {
            // given
            val account = anAccount()
            val mine = create(account, named(text(EN to "Valley Estate")), BOTH)
            create(anAccount(), named(text(EN to "Valley Estate")), BOTH)

            // when
            val found = api.nameOnlyIn(account, Languages.of(listOf(EN)))

            // then
            found shouldContainExactly listOf(mine.id)
        }

        private fun named(name: TranslatedText?) = NewListing(name, null, listOf(anOffer()))
    }

    @Nested
    inner class Change {
        @Test
        fun `keeps an offer of the same size and units, adds a new one, drops the rest`() {
            // given
            val account = anAccount()
            val listing =
                create(
                    account,
                    NewListing(
                        text(PT to "Tinto"),
                        null,
                        listOf(anOffer(), anOffer(volumeMl = 150)),
                    ),
                )
            val bottle = checkNotNull(builder.load(account, listing.id)).offers.first()
            val input =
                NewListing(
                    text(PT to "Tinto"),
                    null,
                    listOf(anOffer(volumeMl = 100, cents = 400), anOffer(cents = 1600)),
                )

            // when
            val changed = change(account, listing.id, input)

            // then
            changed.changed shouldBe true
            val offers = api.get(account, listing.id).offers
            offers.map { it.quantity?.amount to it.price } shouldContainExactly
                listOf(100 to Money.euros(400), 750 to Money.euros(1600))
            checkNotNull(builder.load(account, listing.id)).offers[1].id shouldBe bottle.id
            changed.listing.offers shouldContainExactly offers
        }

        @Test
        fun `refuses two offers of the same size and units, on the offers`() {
            // given
            val account = anAccount()
            val listing = create(account, aListing())
            val input = NewListing(listing.name, null, listOf(anOffer(), anOffer(cents = 900)))

            // when
            val refused = shouldThrow<Invalid> { change(account, listing.id, input) }

            // then
            refused.errors shouldContainExactly
                listOf(FieldError("offers", ErrorCode(ListingErrors.OFFER_DUPLICATE)))
        }

        @Test
        fun `keeps translations in languages the account no longer has`() {
            // given
            val account = anAccount()
            val listing =
                create(
                    account,
                    NewListing(
                        text(PT to "Tinto", EN to "Red"),
                        text(PT to "Seco", EN to "Dry"),
                        emptyList(),
                    ),
                    BOTH,
                )
            val input = NewListing(text(PT to "Rosé"), null, emptyList())

            // when
            change(account, listing.id, input, Languages.DEFAULT)

            // then
            val found = api.get(account, listing.id)
            found.name shouldBe text(PT to "Rosé", EN to "Red")
            found.description shouldBe text(EN to "Dry")
        }

        @Test
        fun `answers unchanged when the listing is sent back as it is`() {
            // given
            val account = anAccount()
            val listing = create(account, aListing())
            val input =
                NewListing(
                    listing.name,
                    listing.description,
                    listing.offers.map { NewOffer(it.quantity, it.units, it.price) },
                )

            // when
            val changed = change(account, listing.id, input)

            // then
            changed shouldBe ListingChange(listing, changed = false)
            builder.load(account, listing.id)?.version shouldBe 0
        }

        @Test
        fun `refuses another account's listing as not found`() {
            // given
            val listing = create(anAccount(), aListing())

            // when
            val refused =
                shouldThrow<NotFound> {
                    change(anAccount(), listing.id, NewListing(null, null, emptyList()))
                }

            // then
            refused.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }

        @Test
        fun `refuses a listing that doesn't exist as not found`() {
            // when
            val refused =
                shouldThrow<NotFound> {
                    change(
                        anAccount(),
                        ListingId(UUID.randomUUID()),
                        NewListing(null, null, emptyList()),
                    )
                }

            // then
            refused.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }
    }

    @Nested
    inner class Photo {
        @Test
        fun `sets the photo, which get answers as its public URL`() {
            // given
            val account = anAccount()
            val listing = create(account, aListing())
            val key = aPhotoKey(account)

            // when
            val changed = calls.inAccount(account) { api.changePhoto(account, listing.id, key) }

            // then
            changed.changed shouldBe true
            changed.listing.photoUrl shouldBe files.publicUrl(key).toString()
            api.get(account, listing.id).photoUrl shouldBe files.publicUrl(key).toString()
        }

        @Test
        fun `answers unchanged when the photo is set again`() {
            // given
            val account = anAccount()
            val listing = create(account, aListing())
            val key = aPhotoKey(account)
            calls.inAccount(account) { api.changePhoto(account, listing.id, key) }

            // when
            val again = calls.inAccount(account) { api.changePhoto(account, listing.id, key) }

            // then
            again.changed shouldBe false
        }

        @Test
        fun `clears the photo, and answers unchanged when there is none`() {
            // given
            val account = anAccount()
            val listing = create(account, aListing())
            calls.inAccount(account) { api.changePhoto(account, listing.id, aPhotoKey(account)) }

            // when
            val removed = calls.inAccount(account) { api.removePhoto(account, listing.id) }
            val again = calls.inAccount(account) { api.removePhoto(account, listing.id) }

            // then
            removed.changed shouldBe true
            removed.listing.photoUrl.shouldBeNull()
            again.changed shouldBe false
            api.get(account, listing.id).photoUrl.shouldBeNull()
        }

        @Test
        fun `refuses another account's listing as not found`() {
            // given
            val listing = create(anAccount(), aListing())
            val account = anAccount()

            // when
            val changing =
                shouldThrow<NotFound> {
                    calls.inAccount(account) {
                        api.changePhoto(account, listing.id, aPhotoKey(account))
                    }
                }
            val removing =
                shouldThrow<NotFound> {
                    calls.inAccount(account) { api.removePhoto(account, listing.id) }
                }

            // then
            changing.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
            removing.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }

        private fun aPhotoKey(account: AccountId) =
            FileKey("accounts/${account.value}/listing/${UUID.randomUUID()}.png")
    }

    @Nested
    inner class Remove {
        @Test
        fun `removes the listing, so getting it is not found`() {
            // given
            val account = anAccount()
            val listing = create(account, aListing())

            // when
            calls.inAccount(account) { api.remove(account, listing.id) }

            // then
            val refused = shouldThrow<NotFound> { api.get(account, listing.id) }
            refused.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }

        @Test
        fun `refuses another account's listing as not found`() {
            // given
            val listing = create(anAccount(), aListing())
            val account = anAccount()

            // when
            val refused =
                shouldThrow<NotFound> {
                    calls.inAccount(
                        account,
                    ) { api.remove(account, listing.id) }
                }

            // then
            refused.code.key shouldBe ListingErrors.LISTING_NOT_FOUND
        }
    }

    private fun change(
        account: AccountId,
        listing: ListingId,
        input: NewListing,
        languages: Languages = Languages.DEFAULT,
    ): ListingChange = calls.inAccount(account) { api.change(account, listing, input, languages) }

    private fun create(
        account: AccountId,
        listing: NewListing,
        languages: Languages = Languages.DEFAULT,
    ): ListingDetails = calls.inAccount(account) { api.create(account, listing, languages) }

    private fun aListing() =
        NewListing(text(PT to "Vinho ${UUID.randomUUID()}"), null, listOf(anOffer()))

    private fun anOffer(
        volumeMl: Int? = 750,
        units: Int = 1,
        cents: Long = 1250,
    ) = NewOffer(
        volumeMl?.let { Quantity.of(it, QuantityUnit.ML) },
        units,
        Money.euros(cents),
    )

    private fun text(
        vararg values: Pair<Language, String>,
        max: Int = 80,
    ): TranslatedText =
        checkNotNull(TranslatedText.of(mapOf(*values), max, ListingErrors.NAME_TOO_LONG))

    private fun unused(
        field: String,
        language: Language,
    ) = FieldError(
        field,
        ErrorCode(ListingErrors.LANGUAGE_UNUSED),
        mapOf("language" to language.key),
    )

    private fun anAccount() = AccountId(UUID.randomUUID())

    private companion object {
        val BOTH = Languages.of(listOf(PT, EN))
    }
}
