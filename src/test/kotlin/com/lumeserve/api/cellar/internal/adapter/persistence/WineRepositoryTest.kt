package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.cellar.testing.WineRows
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DuplicateKeyException
import java.time.Year

@SpringBootTest
@Import(TestDatabase::class, TestClock::class, AccountFixtures::class, CellarFixtures::class)
class WineRepositoryTest(
    private val accounts: AccountBuilder,
    private val builder: WineBuilder,
    private val rows: WineRows,
    private val clock: TestClock,
) {
    @Nested
    inner class Find {
        @Test
        fun `reads a wine back with its facts, its grapes in order and its listing's id`() {
            // given
            val account = accounts.anAccount().id
            val facts =
                WineFacts(
                    Producer.of("Quinta do Crasto"),
                    Region.of("Douro"),
                    builder.grapes("Touriga Nacional", "Tinta Roriz", "Touriga Franca"),
                    Vintage.of(2019, Year.now(clock)),
                    Alcohol.of(140),
                )
            val record = builder.aWine(account, facts, status = WineStatus.PUBLISHED)

            // when
            val found = builder.load(account, record.listing.id)

            // then
            found.shouldNotBeNull() shouldBeTheSameAs record.wine
            found.listing shouldBe record.listing.id
            found.facts.grapes.values
                .map { it.value } shouldContainExactly
                listOf("Touriga Nacional", "Tinta Roriz", "Touriga Franca")
            rows.grapesIn(account, found.listing) shouldContainExactly
                listOf(0 to "Touriga Nacional", 1 to "Tinta Roriz", 2 to "Touriga Franca")
        }

        @Test
        fun `reads a draft with no facts at all`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account)

            // when
            val found = builder.load(account, record.listing.id)

            // then
            found.shouldNotBeNull() shouldBeTheSameAs record.wine
            found.facts shouldBe WineFacts()
        }

        @Test
        fun `reads the grapes by position, whatever order they were written in`() {
            // given
            val account = accounts.anAccount().id
            val wine = builder.aWine(account).listing.id
            rows.addGrapeIn(account, wine, 2, "Tinta Roriz")
            rows.addGrapeIn(account, wine, 0, "Touriga Nacional")
            rows.addGrapeIn(account, wine, 1, "Touriga Franca")

            // when
            val found = builder.load(account, wine)

            // then
            found
                .shouldNotBeNull()
                .facts.grapes.values
                .map { it.value } shouldContainExactly
                listOf("Touriga Nacional", "Touriga Franca", "Tinta Roriz")
        }

        @Test
        fun `doesn't find another account's wine`() {
            // given
            val theirs = builder.aWine(accounts.anAccount().id)
            val mine = accounts.anAccount().id

            // when
            val found = builder.load(mine, theirs.listing.id)

            // then
            found.shouldBeNull()
        }
    }

    @Nested
    inner class GrapesTwice {
        @ParameterizedTest(name = "{0} and {1}")
        @CsvSource(
            "Touriga Nacional, touriga nacional",
            "Baga, Bagá",
            "Alvarinho, ALVARINHO",
        )
        fun `refuses two grapes differing only in case or accents, past the domain's check`(
            first: String,
            second: String,
        ) {
            // given
            val account = accounts.anAccount().id
            val facts = WineFacts(grapes = builder.grapesUnchecked(first, second))

            // when
            val refused = shouldThrow<Refused> { builder.aWine(account, facts) }

            // then
            refused.code.key shouldBe CellarErrors.GRAPES_DUPLICATE
            refused.cause.shouldBeInstanceOf<DuplicateKeyException>()
            rows.idsIn(account, "wine").shouldBeEmpty()
        }

        @Test
        fun `refuses two grapes the domain tells apart but the collation holds equal`() {
            // given
            val account = accounts.anAccount().id
            val facts = WineFacts(grapes = builder.grapes("Weißburgunder", "Weissburgunder"))

            // when
            val refused = shouldThrow<Refused> { builder.aWine(account, facts) }

            // then
            refused.code.key shouldBe CellarErrors.GRAPES_DUPLICATE
        }

        @Test
        fun `keeps the same grape in two wines`() {
            // given
            val account = accounts.anAccount().id
            val first = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga")))

            // when
            val second = builder.aWine(account, WineFacts(grapes = builder.grapes("baga")))

            // then
            builder.load(account, first.listing.id).shouldNotBeNull()
            builder.load(account, second.listing.id).shouldNotBeNull()
        }
    }

    private infix fun Wine.shouldBeTheSameAs(expected: Wine) {
        listing shouldBe expected.listing
        account shouldBe expected.account
        facts shouldBe expected.facts
        status shouldBe expected.status
        createdAt shouldBe expected.createdAt
        version shouldBe expected.version
    }
}
