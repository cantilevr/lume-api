package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class CountNamedOnlyInTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `counts the published wines named only in the language`() {
            // given
            val (account, owner) = aSellerInBothLanguages()
            wines.aPublishedWine(account, name = wines.aText(EN to "Old Vines"))
            wines.aPublishedWine(account, name = wines.aText(EN to "Reserve"))

            // when
            val total = count(account, owner, EN)

            // then
            total shouldBe 2
        }

        @Test
        fun `leaves out drafts, and wines also named in another language`() {
            // given
            val (account, owner) = aSellerInBothLanguages()
            wines.aPublishedWine(account, name = wines.aText(EN to "Old Vines"))
            wines.aWine(account, name = wines.aText(EN to "Reserve"))
            wines.aPublishedWine(
                account,
                name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
            )
            wines.aPublishedWine(account, name = wines.aText(PT to "Reserva"))

            // when
            val english = count(account, owner, EN)
            val portuguese = count(account, owner, PT)

            // then
            english shouldBe 1
            portuguese shouldBe 1
        }

        @Test
        fun `answers 0 when no published wine is named only in the language`() {
            // given
            val (account, owner) = aSellerInBothLanguages()
            wines.aPublishedWine(account)

            // when
            val total = count(account, owner, EN)

            // then
            total shouldBe 0
        }

        @Test
        fun `counts none of another account's wines`() {
            // given
            val (account, owner) = aSellerInBothLanguages()
            val (other, _) = aSellerInBothLanguages()
            wines.aPublishedWine(other, name = wines.aText(EN to "Old Vines"))

            // when
            val total = count(account, owner, EN)

            // then
            total shouldBe 0
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `someone without cellar wines list, as access denied`() {
            // given
            val (account, _) = aSellerInBothLanguages()
            val stranger = people.aPerson()

            // when
            val result = attempt { count(account, stranger, EN) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { count(account, owner, EN) }

            // then
            refusalCode(result) shouldBe "product.off"
        }
    }

    private fun aSellerInBothLanguages(): Pair<AccountId, TestPerson> {
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    languages = Languages.of(listOf(PT, EN)),
                ).id
        return account to people.anOwner(account)
    }

    private fun count(
        account: AccountId,
        by: TestPerson,
        language: Language,
    ): Long = ask(CountNamedOnlyIn.Query(account, language), by = by.actor)
}
