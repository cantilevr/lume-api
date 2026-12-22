package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import com.lumeserve.api.shared.TextId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ListingTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val portuguese = Languages.of(listOf(PT))

    private fun text(vararg values: Pair<Language, String>) =
        TranslatedText.of(
            TextId(UUID.randomUUID()),
            mapOf(*values),
            Listing.NAME_MAX,
            "listing.name.too_long",
        )

    private fun offer(
        quantity: Quantity? = Quantity.of(750, QuantityUnit.ML),
        units: Int = 1,
        cents: Long = 1250,
    ) = Offer.of(OfferId(UUID.randomUUID()), quantity, units, Money.euros(cents))

    private fun create(
        name: TranslatedText? = text(PT to "Quinta do Vale"),
        description: TranslatedText? = null,
        offers: List<Offer> = listOf(offer()),
        languages: Languages = portuguese,
    ) = Listing.create(
        ListingId(UUID.randomUUID()),
        AccountId(UUID.randomUUID()),
        ListingContent(name, description, offers),
        languages,
        now,
    )

    private fun refusals(block: () -> Unit) = shouldThrow<Invalid>(block).errors

    @Nested
    inner class Create {
        @Test
        fun `makes a listing with no photo, at version 0`() {
            // given
            val id = ListingId(UUID.randomUUID())
            val account = AccountId(UUID.randomUUID())
            val offers = listOf(offer())
            val name = text(PT to "Quinta do Vale")
            val description = text(PT to "Seco")
            val content = ListingContent(name, description, offers)

            // when
            val listing = Listing.create(id, account, content, portuguese, now)

            // then
            listing.id shouldBe id
            listing.account shouldBe account
            listing.name shouldBe name
            listing.description shouldBe description
            listing.photo.shouldBeNull()
            listing.offers shouldBe offers
            listing.createdAt shouldBe now
            listing.version shouldBe 0
        }

        @Test
        fun `takes no name and no offers`() {
            // when
            val listing = create(name = null, offers = emptyList())

            // then
            listing.name.shouldBeNull()
            listing.offers shouldBe emptyList()
        }

        @Test
        fun `refuses a text in a language the account doesn't have, on its language's field`() {
            // when
            val errors =
                refusals {
                    create(name = text(PT to "Tinto", EN to "Red"), description = text(EN to "Dry"))
                }

            // then
            errors shouldBe
                listOf("name.en", "description.en").map {
                    FieldError(it, ErrorCode("listing.language.unused"), mapOf("language" to "en"))
                }
        }

        @Test
        fun `refuses two offers of the same quantity and units, at any price`() {
            // when
            val alike = refusals { create(offers = listOf(offer(), offer(cents = 900))) }
            val noQuantity =
                refusals { create(offers = listOf(offer(quantity = null), offer(quantity = null))) }

            // then
            alike shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
            noQuantity shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
        }

        @Test
        fun `takes offers that differ in quantity or units`() {
            // when
            val listing =
                create(
                    offers =
                        listOf(
                            offer(),
                            offer(units = 6),
                            offer(quantity = Quantity.of(1500, QuantityUnit.ML)),
                            offer(quantity = null),
                        ),
                )

            // then
            listing.offers.size shouldBe 4
        }

        @Test
        fun `takes 20 offers and refuses 21`() {
            // given
            fun offers(count: Int) = (1..count).map { offer(units = it) }

            // when
            val most = create(offers = offers(20))
            val tooMany = refusals { create(offers = offers(21)) }

            // then
            most.offers.size shouldBe 20
            tooMany shouldBe
                listOf(
                    FieldError("offers", ErrorCode("listing.offers.too_many"), mapOf("max" to 20)),
                )
        }

        @Test
        fun `refuses everything wrong at once`() {
            // given
            val offers = (1..20).map { offer(units = it) } + offer(units = 1)

            // when
            val errors = refusals { create(name = text(EN to "Red"), offers = offers) }

            // then
            errors shouldBe
                listOf(
                    FieldError(
                        "name.en",
                        ErrorCode("listing.language.unused"),
                        mapOf("language" to "en"),
                    ),
                    FieldError("offers", ErrorCode("listing.offers.too_many"), mapOf("max" to 20)),
                    FieldError("offers", ErrorCode("listing.offer.duplicate")),
                )
        }
    }

    @Nested
    inner class Change {
        private val both = Languages.of(listOf(PT, EN))

        private fun content(
            listing: Listing,
            name: TranslatedText? = listing.name?.let { text(*it.values.toList().toTypedArray()) },
            description: TranslatedText? = null,
            offers: List<Offer> = listing.offers.map(::sent),
        ) = ListingContent(name, description, offers)

        private fun sent(
            offer: Offer,
            cents: Long = offer.price.cents,
        ) = Offer.of(OfferId(UUID.randomUUID()), offer.quantity, offer.units, Money.euros(cents))

        @Test
        fun `keeps an offer sent with the same quantity and units, at the price sent`() {
            // given
            val bottle = offer(cents = 1800)
            val listing = create(offers = listOf(bottle))

            // when
            val changed =
                listing.change(
                    content(listing, offers = listOf(sent(bottle, 2000))),
                    portuguese,
                )

            // then
            changed shouldBe true
            listing.offers.map { it.id } shouldBe listOf(bottle.id)
            listing.offers[0].price shouldBe Money.euros(2000)
        }

        @Test
        fun `adds an offer of another size or units, drops those left out, in the order sent`() {
            // given
            val bottle = offer()
            val glass = offer(quantity = Quantity.of(150, QuantityUnit.ML))
            val listing = create(offers = listOf(bottle, glass))
            val magnum = offer(quantity = Quantity.of(1500, QuantityUnit.ML))
            val case = offer(units = 6)

            // when
            val changed =
                listing.change(
                    content(listing, offers = listOf(magnum, sent(bottle), case)),
                    portuguese,
                )

            // then
            changed shouldBe true
            listing.offers.map { it.id } shouldBe listOf(magnum.id, bottle.id, case.id)
        }

        @Test
        fun `answers false when nothing changes, though every text and offer came with a new id`() {
            // given
            val listing =
                create(description = text(PT to "Seco"), offers = listOf(offer(), offer(units = 6)))
            val before = Triple(listing.name, listing.description, listing.offers)

            // when
            val changed =
                listing.change(
                    content(listing, description = text(PT to "Seco")),
                    portuguese,
                )

            // then
            changed shouldBe false
            Triple(listing.name, listing.description, listing.offers) shouldBe before
        }

        @Test
        fun `keeps every text's translations in languages the account no longer has`() {
            // given
            val listing =
                create(
                    name = text(PT to "Tinto", EN to "Red"),
                    description = text(PT to "Seco", EN to "Dry"),
                    languages = both,
                )
            val nameId = listing.name?.id

            // when
            listing.change(
                content(listing, name = text(PT to "Rosé"), description = null),
                portuguese,
            )

            // then
            listing.name?.id shouldBe nameId
            listing.name?.values shouldBe mapOf(PT to "Rosé", EN to "Red")
            listing.description?.values shouldBe mapOf(EN to "Dry")
        }

        @Test
        fun `refuses everything wrong at once, changing nothing`() {
            // given
            val listing = create()
            val before = Triple(listing.name, listing.description, listing.offers)

            // when
            val errors =
                refusals {
                    listing.change(
                        content(
                            listing,
                            name = text(PT to "Tinto", EN to "Red"),
                            offers = listOf(sent(listing.offers[0]), offer(cents = 900)),
                        ),
                        portuguese,
                    )
                }

            // then
            errors shouldBe
                listOf(
                    FieldError(
                        "name.en",
                        ErrorCode("listing.language.unused"),
                        mapOf("language" to "en"),
                    ),
                    FieldError("offers", ErrorCode("listing.offer.duplicate")),
                )
            Triple(listing.name, listing.description, listing.offers) shouldBe before
        }

        @Test
        fun `refuses on its own each part changed alone`() {
            // given
            val listing = create()

            // when
            val name = refusals { listing.rename(text(EN to "Red"), portuguese) }
            val description = refusals { listing.changeDescription(text(EN to "Dry"), portuguese) }
            val offers = refusals { listing.changeOffers(listOf(offer(), offer())) }

            // then
            name shouldBe
                listOf(
                    FieldError(
                        "name.en",
                        ErrorCode("listing.language.unused"),
                        mapOf("language" to "en"),
                    ),
                )
            description shouldBe
                listOf(
                    FieldError(
                        "description.en",
                        ErrorCode("listing.language.unused"),
                        mapOf("language" to "en"),
                    ),
                )
            offers shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
        }
    }

    @Nested
    inner class Photo {
        private val key = FileKey("accounts/a/listing/${UUID.randomUUID()}.png")

        @Test
        fun `sets the photo, answering whether it changed`() {
            // given
            val listing = create()

            // when
            val changed = listing.changePhoto(key)
            val again = listing.changePhoto(key)

            // then
            changed shouldBe true
            again shouldBe false
            listing.photo shouldBe key
        }

        @Test
        fun `clears the photo, answering whether it had one`() {
            // given
            val listing = create().apply { changePhoto(key) }

            // when
            val removed = listing.removePhoto()
            val again = listing.removePhoto()

            // then
            removed shouldBe true
            again shouldBe false
            listing.photo.shouldBeNull()
        }
    }

    @Nested
    inner class PhotoRules {
        @Test
        fun `take PNG, JPEG or WebP, up to 5 MB, refusing with listing's codes`() {
            // given
            val rules = Listing.PHOTO_RULES

            // when, then
            rules.types shouldBe setOf(FileType.PNG, FileType.JPEG, FileType.WEBP)
            rules.maxSize shouldBe 5_242_880
            rules.checkDeclared("image/webp", 5_242_880) shouldBe FileType.WEBP
            shouldThrow<InvalidValue> { rules.checkDeclared("image/gif", 1) }.code shouldBe
                ListingErrors.PHOTO_WRONG_TYPE
            shouldThrow<InvalidValue> { rules.checkDeclared("image/png", 5_242_881) }.code shouldBe
                ListingErrors.PHOTO_TOO_LARGE
            rules.notUploaded shouldBe ListingErrors.PHOTO_NOT_UPLOADED
        }
    }
}
