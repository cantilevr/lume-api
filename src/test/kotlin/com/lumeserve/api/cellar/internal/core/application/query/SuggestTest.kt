package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField.GRAPE
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField.PRODUCER
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField.REGION
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.context.annotation.Import
import java.time.Duration

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class SuggestTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `reads the producers starting with the prefix, case and accents ignored, in order`() {
            // given
            val (account, owner) = aSeller()
            aWineBy(account, "Quinta do Crasto")
            aWineBy(account, "QUINTA da Pellada")
            aWineBy(account, "Luis Pato")
            aWineBy(account, "A Quinta")
            wines.aWine(account)

            // when
            val values = suggest(account, owner, PRODUCER, "quín")

            // then
            values shouldContainExactly listOf("QUINTA da Pellada", "Quinta do Crasto")
        }

        @Test
        fun `reads the regions the same way`() {
            // given
            val (account, owner) = aSeller()
            wines.aWine(
                account,
                WineFacts(producer = Producer.of("Dão"), region = Region.of("Dão")),
            )
            wines.aWine(account, WineFacts(region = Region.of("Douro")))
            wines.aWine(account, WineFacts(region = Region.of("Bairrada")))

            // when
            val values = suggest(account, owner, REGION, "D")

            // then
            values shouldContainExactly listOf("Dão", "Douro")
        }

        @Test
        fun `reads the grapes among every wine's, the same way`() {
            // given
            val (account, owner) = aSeller()
            wines.aWine(account, WineFacts(grapes = wines.grapes("Baga", "Touriga Nacional")))
            wines.aWine(account, WineFacts(grapes = wines.grapes("Tinta Roriz", "Touriga Franca")))
            wines.aWine(account, WineFacts(producer = Producer.of("Touriga")))

            // when
            val values = suggest(account, owner, GRAPE, "TOU")

            // then
            values shouldContainExactly listOf("Touriga Franca", "Touriga Nacional")
        }

        @Test
        fun `answers at most 10, the first in order`() {
            // given
            val (account, owner) = aSeller()
            (12 downTo 1).forEach { aWineBy(account, "Produtor ${it.toString().padStart(2, '0')}") }

            // when
            val values = suggest(account, owner, PRODUCER, "produtor")

            // then
            values shouldContainExactly (1..10).map { "Produtor ${it.toString().padStart(2, '0')}" }
        }

        @Test
        fun `reads drafts and published wines both`() {
            // given
            val (account, owner) = aSeller()
            aWineBy(account, "Luis Pato")
            wines.aWine(
                account,
                WineFacts(producer = Producer.of("Lua Cheia")),
                status = WineStatus.PUBLISHED,
            )

            // when
            val values = suggest(account, owner, PRODUCER, "lu")

            // then
            values shouldContainExactly listOf("Lua Cheia", "Luis Pato")
        }

        @Test
        fun `matches percent, underscore and backslash as themselves`() {
            // given
            val (account, owner) = aSeller()
            listOf("100% Baga", "1000 Baga", "A_B", "AXB", "A\\B", "AB").forEach {
                aWineBy(account, it)
            }

            // when
            val percent = suggest(account, owner, PRODUCER, "100%")
            val underscore = suggest(account, owner, PRODUCER, "A_")
            val backslash = suggest(account, owner, PRODUCER, "A\\")

            // then
            percent shouldContainExactly listOf("100% Baga")
            underscore shouldContainExactly listOf("A_B")
            backslash shouldContainExactly listOf("A\\B")
        }

        @Test
        fun `trims the prefix, holding it to 120 characters once trimmed`() {
            // given
            val (account, owner) = aSeller()
            val longest = "a".repeat(Suggest.PREFIX_MAX)
            aWineBy(account, longest)
            aWineBy(account, "Quinta do Crasto")

            // when
            val trimmed = suggest(account, owner, PRODUCER, "  quinta ")
            val padded = suggest(account, owner, PRODUCER, " $longest ")

            // then
            trimmed shouldContainExactly listOf("Quinta do Crasto")
            padded shouldContainExactly listOf(longest)
        }

        @ParameterizedTest
        @ValueSource(strings = ["", "   "])
        fun `answers nothing for a blank prefix`(prefix: String) {
            // given
            val (account, owner) = aSeller()
            aWineBy(account, "Quinta do Crasto")

            // when
            val values = suggest(account, owner, PRODUCER, prefix)

            // then
            values.shouldBeEmpty()
        }

        @Test
        fun `answers nothing for a prefix over 120 characters, though it would match`() {
            // given
            val (account, owner) = aSeller()
            aWineBy(account, "ß".repeat(Suggest.PREFIX_MAX))

            // when
            val values = suggest(account, owner, PRODUCER, "s".repeat(Suggest.PREFIX_MAX + 2))

            // then
            values.shouldBeEmpty()
        }

        @Test
        fun `reads none of another account's values`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            aWineBy(other, "Quinta do Crasto")
            wines.aWine(
                other,
                WineFacts(region = Region.of("Douro"), grapes = wines.grapes("Baga")),
            )

            // when
            val producers = suggest(account, owner, PRODUCER, "q")
            val regions = suggest(account, owner, REGION, "d")
            val grapes = suggest(account, owner, GRAPE, "b")

            // then
            producers.shouldBeEmpty()
            regions.shouldBeEmpty()
            grapes.shouldBeEmpty()
        }
    }

    @Nested
    @Isolated
    inner class `Moving the clock` {
        @Test
        fun `answers values the collation holds equal once, as the newest wine spells it`() {
            // given
            val (account, owner) = aSeller()
            aWineBy(account, "Niepoort")
            clock.advance(Duration.ofMinutes(1))
            aWineBy(account, "NIEPOÓRT")
            clock.advance(Duration.ofMinutes(1))
            aWineBy(account, "niepoort")
            clock.advance(Duration.ofMinutes(1))
            wines.aWine(account, WineFacts(grapes = wines.grapes("Baga")))
            clock.advance(Duration.ofMinutes(1))
            wines.aWine(account, WineFacts(grapes = wines.grapes("BAGA")))

            // when
            val producers = suggest(account, owner, PRODUCER, "n")
            val grapes = suggest(account, owner, GRAPE, "b")

            // then
            producers shouldContainExactly listOf("niepoort")
            grapes shouldContainExactly listOf("BAGA")
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `someone without cellar wines list, as access denied`() {
            // given
            val (account, _) = aSeller()
            val stranger = people.aPerson()

            // when
            val result = attempt { suggest(account, stranger, PRODUCER, "q") }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun aWineBy(
        account: AccountId,
        producer: String,
    ) = wines.aWine(account, WineFacts(producer = Producer.of(producer)))

    private fun suggest(
        account: AccountId,
        by: TestPerson,
        field: SuggestionField,
        prefix: String,
    ): List<String> = ask(Suggest.Query(account, field, prefix), by = by.actor)
}
