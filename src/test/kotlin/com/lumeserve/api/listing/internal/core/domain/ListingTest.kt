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

    private fun text(
        vararg values: Pair<Language, String>,
        max: Int = Listing.NAME_MAX,
    ) = TranslatedText.of(TextId(UUID.randomUUID()), mapOf(*values), max, "listing.name.too_long")

    private fun offer(
        label: TranslatedText? = null,
        quantity: Quantity? = Quantity.of(750, QuantityUnit.ML),
        units: Int = 1,
        cents: Long = 1250,
    ) = Offer.of(OfferId(UUID.randomUUID()), label, quantity, units, Money.euros(cents))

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
                    create(
                        name = text(PT to "Tinto", EN to "Red"),
                        description = text(EN to "Dry"),
                        offers = listOf(offer(), offer(label = text(EN to "Glass"))),
                    )
                }

            // then
            errors shouldBe
                listOf("name.en", "description.en", "offers[1].label.en").map {
                    FieldError(it, ErrorCode("listing.language.unused"), mapOf("language" to "en"))
                }
        }

        @Test
        fun `refuses two offers alike at any price, labels ignoring case and accents`() {
            // when
            val alike =
                refusals {
                    create(
                        offers =
                            listOf(
                                offer(text(PT to "Garrafão"), cents = 1250),
                                offer(text(PT to "garrafao"), cents = 900),
                            ),
                    )
                }
            val unlabelled = refusals { create(offers = listOf(offer(), offer(cents = 900))) }

            // then
            alike shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
            unlabelled shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
        }

        @Test
        fun `takes labels that differ in any language`() {
            // given
            val both = Languages.of(listOf(PT, EN))

            // when
            val oneMore =
                create(
                    offers =
                        listOf(offer(text(PT to "Copo")), offer(text(PT to "Copo", EN to "Glass"))),
                    languages = both,
                )
            val secondDiffers =
                create(
                    offers =
                        listOf(
                            offer(text(PT to "Copo", EN to "Glass")),
                            offer(text(PT to "Copo", EN to "Cup")),
                        ),
                    languages = both,
                )

            // then
            oneMore.offers.size shouldBe 2
            secondDiffers.offers.size shouldBe 2
        }

        @Test
        fun `takes offers that differ in label, quantity or units`() {
            // when
            val listing =
                create(
                    offers =
                        listOf(
                            offer(),
                            offer(units = 6),
                            offer(quantity = Quantity.of(1500, QuantityUnit.ML)),
                            offer(label = text(PT to "Magnum")),
                            offer(quantity = null),
                        ),
                )

            // then
            listing.offers.size shouldBe 5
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
            val offers = listOf(offer(text(EN to "Glass"))) + (1..20).map { offer(units = it) }

            // when
            val errors = refusals { create(offers = offers + offer(units = 1)) }

            // then
            errors shouldBe
                listOf(
                    FieldError(
                        "offers[0].label.en",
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

        private fun kept(
            offer: Offer,
            label: TranslatedText? = offer.label?.let { text(*it.values.toList().toTypedArray()) },
            cents: Long = offer.price.cents,
        ) = EditedOffer.Kept(
            Offer.of(offer.id, label, offer.quantity, offer.units, Money.euros(cents)),
        )

        private fun added(offer: Offer) = EditedOffer.Added(offer)

        private fun edit(
            listing: Listing,
            name: TranslatedText? = listing.name?.let { text(*it.values.toList().toTypedArray()) },
            description: TranslatedText? = null,
            offers: List<EditedOffer> = listing.offers.map { kept(it) },
        ) = ListingEdit(name, description, offers)

        @Test
        fun `keeps an offer sent with its id, adds one sent without, drops the ones left out`() {
            // given
            val first = offer(cents = 1800)
            val second = offer(quantity = Quantity.of(150, QuantityUnit.ML))
            val listing = create(offers = listOf(first, second))
            val glass = offer(label = text(PT to "Copo", max = Offer.LABEL_MAX))

            // when
            val changed =
                listing.change(
                    edit(listing, offers = listOf(added(glass), kept(first, cents = 2000))),
                    portuguese,
                )

            // then
            changed shouldBe true
            listing.offers.map { it.id } shouldBe listOf(glass.id, first.id)
            listing.offers[1].price shouldBe Money.euros(2000)
        }

        @Test
        fun `answers false when nothing changes, though every text came with a new id`() {
            // given
            val listing =
                create(
                    description = text(PT to "Seco"),
                    offers = listOf(offer(label = text(PT to "Copo", max = Offer.LABEL_MAX))),
                )
            val before = Triple(listing.name, listing.description, listing.offers)

            // when
            val changed =
                listing.change(
                    edit(listing, description = text(PT to "Seco")),
                    portuguese,
                )

            // then
            changed shouldBe false
            Triple(listing.name, listing.description, listing.offers) shouldBe before
        }

        @Test
        fun `keeps every text's translations in languages the account no longer has`() {
            // given
            val label = text(PT to "Copo", EN to "Glass", max = Offer.LABEL_MAX)
            val listing =
                create(
                    name = text(PT to "Tinto", EN to "Red"),
                    description = text(PT to "Seco", EN to "Dry"),
                    offers = listOf(offer(label = label)),
                    languages = both,
                )
            val nameId = listing.name?.id

            // when
            listing.change(
                edit(
                    listing,
                    name = text(PT to "Rosé"),
                    description = null,
                    offers = listOf(kept(listing.offers[0], label = null)),
                ),
                portuguese,
            )

            // then
            listing.name?.id shouldBe nameId
            listing.name?.values shouldBe mapOf(PT to "Rosé", EN to "Red")
            listing.description?.values shouldBe mapOf(EN to "Dry")
            listing.offers[0].label?.values shouldBe mapOf(EN to "Glass")
        }

        @Test
        fun `refuses an id the listing doesn't hold, and one sent twice, on the offer's id`() {
            // given
            val held = offer()
            val listing = create(offers = listOf(held))
            val stranger = offer(units = 2)

            // when
            val errors =
                refusals {
                    listing.change(
                        edit(
                            listing,
                            offers = listOf(kept(held), kept(stranger), kept(held, cents = 99)),
                        ),
                        portuguese,
                    )
                }

            // then
            errors shouldBe
                listOf(
                    FieldError("offers[1].id", ErrorCode("listing.offer.not_found")),
                    FieldError("offers[2].id", ErrorCode("listing.offer.repeated")),
                    FieldError("offers", ErrorCode("listing.offer.duplicate")),
                )
            listing.offers shouldBe listOf(held)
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
                        edit(
                            listing,
                            name = text(PT to "Tinto", EN to "Red"),
                            offers =
                                listOf(
                                    added(
                                        offer(label = text(EN to "Glass", max = Offer.LABEL_MAX)),
                                    ),
                                    kept(offer()),
                                ),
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
                    FieldError(
                        "offers[0].label.en",
                        ErrorCode("listing.language.unused"),
                        mapOf("language" to "en"),
                    ),
                    FieldError("offers[1].id", ErrorCode("listing.offer.not_found")),
                )
            Triple(listing.name, listing.description, listing.offers) shouldBe before
        }

        @Test
        fun `refuses offers alike as sent, though their hidden translations differ`() {
            // given
            val glass = offer(label = text(PT to "Copo", EN to "Glass", max = Offer.LABEL_MAX))
            val cup = offer(label = text(PT to "Copo", EN to "Cup", max = Offer.LABEL_MAX))
            val listing = create(offers = listOf(glass, cup), languages = both)

            // when
            val errors =
                refusals {
                    listing.change(
                        edit(
                            listing,
                            offers =
                                listOf(
                                    kept(glass, label = text(PT to "Copo", max = Offer.LABEL_MAX)),
                                    kept(cup, label = text(PT to "Copo", max = Offer.LABEL_MAX)),
                                ),
                        ),
                        portuguese,
                    )
                }

            // then
            errors shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
        }

        @Test
        fun `refuses on its own each part changed alone`() {
            // given
            val listing = create()

            // when
            val name = refusals { listing.rename(text(EN to "Red"), portuguese) }
            val description = refusals { listing.changeDescription(text(EN to "Dry"), portuguese) }
            val offers = refusals { listing.changeOffers(listOf(kept(offer())), portuguese) }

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
            offers shouldBe listOf(FieldError("offers[0].id", ErrorCode("listing.offer.not_found")))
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
