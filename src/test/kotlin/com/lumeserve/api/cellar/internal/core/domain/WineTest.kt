package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.listing.Quantity
import com.lumeserve.api.listing.QuantityUnit
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class WineTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val bottle = WineOffer(Quantity.of(750, QuantityUnit.ML), 1)
    private val complete = WineListing(named = true, offers = listOf(bottle))
    private val bare = WineListing(named = false, offers = emptyList())
    private val facts =
        WineFacts(
            producer = Producer.of("Quinta do Crasto"),
            region = Region.of("Douro"),
            grapes = Grapes.of(listOf(Grape.of("Touriga Nacional"))),
            alcohol = Alcohol.of(135),
        )

    @Nested
    inner class Add {
        @Test
        fun `adds a draft at version 0, however incomplete`() {
            // given
            val listing = ListingId(UUID.randomUUID())
            val account = AccountId(UUID.randomUUID())

            // when
            val wine = Wine.add(listing, account, WineFacts(), now)

            // then
            wine.listing shouldBe listing
            wine.account shouldBe account
            wine.facts shouldBe WineFacts()
            wine.sheet.shouldBeNull()
            wine.status shouldBe WineStatus.DRAFT
            wine.createdAt shouldBe now
            wine.version shouldBe 0
        }
    }

    @Nested
    inner class Missing {
        @Test
        fun `lists producer, alcohol, name and offers, in that order`() {
            aWine(WineFacts()).missing(bare) shouldBe
                listOf("producer", "alcohol", "name", "offers")
        }

        @Test
        fun `lists nothing for a complete wine`() {
            aWine(facts).missing(complete).shouldBeEmpty()
        }

        @Test
        fun `needs no vintage, region or grapes`() {
            // given
            val wine = aWine(WineFacts(producer = facts.producer, alcohol = facts.alcohol))

            // when, then
            wine.missing(complete).shouldBeEmpty()
        }

        @Test
        fun `takes alcohol-free as alcohol`() {
            aWine(facts.copy(alcohol = Alcohol.of(0))).missing(complete).shouldBeEmpty()
        }
    }

    @Nested
    inner class Publish {
        @Test
        fun `publishes a complete draft`() {
            // given
            val wine = aWine(facts)

            // when
            val changed = wine.publish(complete)

            // then
            changed shouldBe true
            wine.status shouldBe WineStatus.PUBLISHED
        }

        @Test
        fun `refuses an incomplete draft, naming what is missing`() {
            // given
            val wine = aWine(WineFacts(alcohol = facts.alcohol))

            // when
            val refused =
                shouldThrow<Refused> {
                    wine.publish(
                        WineListing(named = false, offers = listOf(bottle)),
                    )
                }

            // then
            refused.code.key shouldBe "cellar.wine.incomplete"
            refused.params shouldBe mapOf("missing" to listOf("producer", "name"))
            wine.status shouldBe WineStatus.DRAFT
        }

        @Test
        fun `changes nothing on a published wine`() {
            // given
            val wine = aWine(facts, WineStatus.PUBLISHED)

            // when
            val changed = wine.publish(bare)

            // then
            changed shouldBe false
            wine.status shouldBe WineStatus.PUBLISHED
        }
    }

    @Nested
    inner class Unpublish {
        @Test
        fun `takes a published wine back to a draft, keeping its facts`() {
            // given
            val wine = aWine(facts, WineStatus.PUBLISHED)

            // when
            val changed = wine.unpublish()

            // then
            changed shouldBe true
            wine.status shouldBe WineStatus.DRAFT
            wine.facts shouldBe facts
        }

        @Test
        fun `changes nothing on a draft`() {
            // given
            val wine = aWine(facts)

            // when, then
            wine.unpublish() shouldBe false
        }
    }

    @Nested
    inner class ChangeFacts {
        @Test
        fun `changes a draft's facts, leaving it incomplete`() {
            // given
            val wine = aWine(facts)
            val changed = WineFacts(region = Region.of("Dão"))

            // when
            val answer = wine.changeFacts(changed, bare)

            // then
            answer shouldBe true
            wine.facts shouldBe changed
        }

        @Test
        fun `changes a published wine's facts that keep it complete`() {
            // given
            val wine = aWine(facts, WineStatus.PUBLISHED)
            val changed = facts.copy(region = null, grapes = Grapes.NONE)

            // when
            val answer = wine.changeFacts(changed, complete)

            // then
            answer shouldBe true
            wine.facts shouldBe changed
        }

        @Test
        fun `answers false when the facts are the same`() {
            // given
            val wine = aWine(facts)
            val same = facts.copy(producer = Producer.of(" Quinta do Crasto "))

            // when, then
            wine.changeFacts(same, bare) shouldBe false
        }

        @Test
        fun `answers false when a complete published wine's facts are the same`() {
            // given
            val wine = aWine(facts, WineStatus.PUBLISHED)

            // when, then
            wine.changeFacts(facts, complete) shouldBe false
        }

        @Test
        fun `refuses a change that leaves a published wine incomplete, changing nothing`() {
            // given
            val wine = aWine(facts, WineStatus.PUBLISHED)

            // when
            val refused =
                shouldThrow<Refused> { wine.changeFacts(facts.copy(producer = null), complete) }

            // then
            refused.code.key shouldBe "cellar.wine.incomplete"
            refused.params shouldBe mapOf("missing" to listOf("producer"))
            wine.facts shouldBe facts
        }

        @Test
        fun `refuses when the listing to be saved leaves a published wine incomplete`() {
            // given
            val wine = aWine(facts, WineStatus.PUBLISHED)
            val noOffers = WineListing(named = true, offers = emptyList())

            // when
            val refused = shouldThrow<Refused> { wine.changeFacts(facts, noOffers) }

            // then
            refused.params shouldBe mapOf("missing" to listOf("offers"))
        }
    }

    @Nested
    inner class Sheet {
        private val key = FileKey("accounts/a/cellar/sheet.pdf")

        @Test
        fun `sets a sheet, and the same one again changes nothing`() {
            // given
            val wine = aWine(facts)

            // when
            val changed = wine.changeSheet(key)
            val again = wine.changeSheet(key)

            // then
            changed shouldBe true
            again shouldBe false
            wine.sheet shouldBe key
        }

        @Test
        fun `removes the sheet, and removing none changes nothing`() {
            // given
            val wine = aWine(facts, sheet = key)

            // when
            val removed = wine.removeSheet()
            val again = wine.removeSheet()

            // then
            removed shouldBe true
            again shouldBe false
            wine.sheet.shouldBeNull()
        }
    }

    private fun aWine(
        facts: WineFacts,
        status: WineStatus = WineStatus.DRAFT,
        sheet: FileKey? = null,
    ) = Wine(
        ListingId(UUID.randomUUID()),
        AccountId(UUID.randomUUID()),
        facts,
        sheet,
        status,
        now,
        version = 3,
    )
}
