package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(TestDatabase::class, TestClock::class, AccountFixtures::class, CellarFixtures::class)
class SameWineRepositoryTest(
    private val accounts: AccountBuilder,
    private val builder: WineBuilder,
) {
    private fun aWine(
        account: AccountId,
        producer: String,
        vintage: Int?,
        region: String? = null,
    ) = builder.aWine(
        account,
        WineFacts(
            Producer.of(producer),
            Region.of(region),
            vintage = vintage?.let(Vintage::stored),
        ),
    )

    private fun producer(name: String) = checkNotNull(Producer.of(name))

    @Test
    fun `finds the account's wines with the producer, case and accents ignored, and the vintage`() {
        // given
        val account = accounts.anAccount().id
        val douro = aWine(account, "Quinta do Côtto", 2019, "Douro")
        val bairrada = aWine(account, "QUINTA DO COTTO", 2019, "Bairrada")
        aWine(account, "Quinta do Côtto", 2020)
        aWine(account, "Quinta do Crasto", 2019)

        // when
        val found =
            builder.findSame(
                account,
                account,
                producer("quinta do cotto"),
                Vintage.stored(2019),
            )

        // then
        found shouldContainExactly listOf(bairrada.listing.id, douro.listing.id)
    }

    @Test
    fun `two wines without a vintage match, and none matches one with a vintage`() {
        // given
        val account = accounts.anAccount().id
        val tawny = aWine(account, "Ramos Pinto", null)
        aWine(account, "Ramos Pinto", 2019)

        // when
        val found = builder.findSame(account, account, producer("Ramos Pinto"), null)

        // then
        found shouldContainExactly listOf(tawny.listing.id)
    }

    @Test
    fun `leaves out the wine given as except, so a wine is never its own twin`() {
        // given
        val account = accounts.anAccount().id
        val wine = aWine(account, "Luis Pato", 2019)

        // when
        val found =
            builder.findSame(
                account,
                account,
                producer("Luis Pato"),
                Vintage.stored(2019),
                except = wine.listing.id,
            )

        // then
        found.shouldBeEmpty()
    }

    @Test
    fun `finds none of another account's wines, even in a transaction that could see them`() {
        // given
        val account = accounts.anAccount().id
        val other = accounts.anAccount().id
        aWine(other, "Luis Pato", 2019)

        // when
        val asked = builder.findSame(other, account, producer("Luis Pato"), Vintage.stored(2019))
        val seen = builder.findSame(account, account, producer("Luis Pato"), Vintage.stored(2019))

        // then
        asked.shouldBeEmpty()
        seen.shouldBeEmpty()
    }
}
