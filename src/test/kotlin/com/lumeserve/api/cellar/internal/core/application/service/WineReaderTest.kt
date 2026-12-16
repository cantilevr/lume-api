package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@SpringBootTest
@Import(TestDatabase::class, TestClock::class, AccountFixtures::class, CellarFixtures::class)
class WineReaderTest(
    private val accounts: AccountBuilder,
    private val builder: WineBuilder,
    private val reader: WineReader,
) {
    @Nested
    inner class Get {
        @Test
        fun `answers the wine with its listing and the account's languages`() {
            // given
            val languages = Languages.of(listOf(EN, PT))
            val account = accounts.anAccount(languages = languages).id
            val record =
                builder.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato"), grapes = builder.grapes("Baga")),
                    name = builder.aText(PT to "Vinhas Velhas"),
                    offers = listOf(builder.anOffer()),
                )

            // when
            val found = reader.get(account, record.listing.id)

            // then
            found.wine.facts shouldBe record.wine.facts
            found.listing shouldBe record.listing
            found.languages shouldBe languages
        }

        @Test
        fun `refuses another account's wine as not found`() {
            // given
            val theirs = builder.aWine(accounts.anAccount().id)
            val mine = accounts.anAccount().id

            // when
            val refused = shouldThrow<NotFound> { reader.get(mine, theirs.listing.id) }

            // then
            refused.code.key shouldBe CellarErrors.WINE_NOT_FOUND
        }

        @Test
        fun `refuses an id with no wine as not found`() {
            // given
            val account = accounts.anAccount().id

            // when
            val refused =
                shouldThrow<NotFound> { reader.get(account, ListingId(UUID.randomUUID())) }

            // then
            refused.code.key shouldBe CellarErrors.WINE_NOT_FOUND
        }
    }

    @Nested
    inner class Published {
        @Test
        fun `answers a published wine with its listing and the account's languages`() {
            // given
            val languages = Languages.of(listOf(EN, PT))
            val account = accounts.anAccount(languages = languages).id
            val record = builder.aPublishedWine(account)

            // when
            val found = reader.published(account, record.listing.id)

            // then
            found.wine.facts shouldBe record.wine.facts
            found.listing shouldBe record.listing
            found.languages shouldBe languages
        }

        @Test
        fun `refuses a draft as not found`() {
            // given
            val account = accounts.anAccount().id
            val draft = builder.aWine(account)

            // when
            val refused = shouldThrow<NotFound> { reader.published(account, draft.listing.id) }

            // then
            refused.code.key shouldBe CellarErrors.WINE_NOT_FOUND
        }

        @Test
        fun `refuses another account's wine as not found`() {
            // given
            val theirs = builder.aPublishedWine(accounts.anAccount().id)
            val mine = accounts.anAccount().id

            // when
            val refused = shouldThrow<NotFound> { reader.published(mine, theirs.listing.id) }

            // then
            refused.code.key shouldBe CellarErrors.WINE_NOT_FOUND
        }

        @Test
        fun `refuses an id with no wine as not found`() {
            // given
            val account = accounts.anAccount().id

            // when
            val refused =
                shouldThrow<NotFound> { reader.published(account, ListingId(UUID.randomUUID())) }

            // then
            refused.code.key shouldBe CellarErrors.WINE_NOT_FOUND
        }
    }

    @Nested
    inner class WithPublished {
        @Test
        fun `answers the accounts among those given with a published wine, across every account`() {
            // given
            val selling = accounts.anAccount().id
            val alsoSelling = accounts.anAccount().id
            val drafting = accounts.anAccount().id
            val empty = accounts.anAccount().id
            val notAsked = accounts.anAccount().id
            builder.aPublishedWine(selling)
            builder.aWine(selling)
            builder.aPublishedWine(alsoSelling)
            builder.aWine(drafting)
            builder.aPublishedWine(notAsked)

            // when
            val found = reader.withPublished(setOf(selling, alsoSelling, drafting, empty))

            // then
            found shouldBe setOf(selling, alsoSelling)
        }

        @Test
        fun `answers none for no accounts`() {
            // when
            val found = reader.withPublished(emptySet())

            // then
            found shouldBe emptySet()
        }
    }
}
