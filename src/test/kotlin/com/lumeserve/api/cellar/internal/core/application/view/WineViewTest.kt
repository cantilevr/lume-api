package com.lumeserve.api.cellar.internal.core.application.view

import com.lumeserve.api.cellar.internal.core.application.service.WineRecord
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.listing.ListingDetails
import com.lumeserve.api.listing.ListingOffer
import com.lumeserve.api.listing.Quantity
import com.lumeserve.api.listing.QuantityUnit
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class WineViewTest {
    @Nested
    inner class Missing {
        @Test
        fun `a name only in a language the account doesn't have is missing`() {
            // given
            val record =
                aCompleteWine(name = EN to "Old Vines", languages = Languages.of(listOf(PT)))

            // when
            val view = WineView.from(record, sheetUrl = null)

            // then
            view.missing shouldContainExactly listOf("name")
        }

        @Test
        fun `a name in one of the account's languages is not missing`() {
            // given
            val record =
                aCompleteWine(name = EN to "Old Vines", languages = Languages.of(listOf(PT, EN)))

            // when
            val view = WineView.from(record, sheetUrl = null)

            // then
            view.missing.shouldBeEmpty()
        }
    }

    private fun aCompleteWine(
        name: Pair<Language, String>,
        languages: Languages,
    ): WineRecord {
        val id = ListingId(UUID.randomUUID())
        val facts = WineFacts(producer = Producer.of("Luis Pato"), alcohol = Alcohol.of(135))
        val wine = Wine.add(id, AccountId(UUID.randomUUID()), facts, Instant.EPOCH)
        val offer =
            ListingOffer(
                OfferId(UUID.randomUUID()),
                null,
                Quantity.of(750, QuantityUnit.ML),
                1,
                Money.euros(1250),
            )
        val text = TranslatedText.of(mapOf(name), max = 120, tooLong = "test.too_long")
        return WineRecord(wine, ListingDetails(id, text, null, null, listOf(offer)), languages)
    }
}
