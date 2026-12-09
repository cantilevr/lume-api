package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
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
    ) = TranslatedText.of(mapOf(*values), max, "listing.name.too_long")

    private fun offer(
        label: TranslatedText? = null,
        quantity: Quantity? = Quantity.of(750, QuantityUnit.ML),
        units: Int = 1,
    ) = Offer.of(OfferId(UUID.randomUUID()), label, quantity, units, Money.euros(1250))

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
            // when
            val listing = create()

            // then
            listing.name shouldBe text(PT to "Quinta do Vale")
            listing.photo.shouldBeNull()
            listing.offers.size shouldBe 1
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
        fun `refuses two offers alike, labels compared ignoring case and accents`() {
            // when
            val alike =
                refusals {
                    create(
                        offers =
                            listOf(
                                offer(text(PT to "Garrafão")),
                                offer(
                                    text(PT to "garrafao"),
                                ),
                            ),
                    )
                }
            val unlabelled = refusals { create(offers = listOf(offer(), offer())) }

            // then
            alike shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
            unlabelled shouldBe listOf(FieldError("offers", ErrorCode("listing.offer.duplicate")))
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
    }
}
