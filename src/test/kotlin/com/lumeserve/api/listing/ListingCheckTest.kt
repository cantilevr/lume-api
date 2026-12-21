package com.lumeserve.api.listing

import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.listing.testing.ListingFixtures
import com.lumeserve.api.listing.testing.ListingRows
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Money
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@SpringBootTest
@Import(
    TestDatabase::class,
    TestClock::class,
    AccountFixtures::class,
    ListingFixtures::class,
    CommandRows::class,
)
class ListingCheckTest(
    private val api: ListingApi,
    private val calls: InCommand,
    private val rows: ListingRows,
) {
    @Test
    fun `refuses an offer's values as create does, each on its field`() {
        // given
        val listing =
            NewListing(
                name = text(PT to "Tinto"),
                description = null,
                offers = listOf(anOffer(units = 0), anOffer(volumeMl = 150, cents = 0)),
            )

        // when
        val (checked, created) = refusedByBoth(listing)

        // then
        checked.errors shouldContainExactly created.errors
        checked.errors shouldContainExactly
            listOf(
                FieldError("offers[0].units", ErrorCode(ListingErrors.OFFER_UNITS_INVALID)),
                FieldError("offers[1].price", ErrorCode(ListingErrors.OFFER_PRICE_INVALID)),
            )
    }

    @Test
    fun `refuses a text longer than the domain takes as create does, on its language's field`() {
        // given
        val listing =
            NewListing(
                name = text(PT to "a".repeat(121), max = 200),
                description = null,
                offers = listOf(anOffer()),
            )

        // when
        val (checked, created) = refusedByBoth(listing)

        // then
        checked.errors shouldContainExactly created.errors
        checked.errors shouldContainExactly
            listOf(
                FieldError("name.pt", ErrorCode(ListingErrors.NAME_TOO_LONG), mapOf("max" to 120)),
            )
    }

    @Test
    fun `refuses a text in a language the account lacks as create does, on that language`() {
        // given
        val listing =
            NewListing(
                name = text(PT to "Tinto", EN to "Red"),
                description = null,
                offers = listOf(anOffer(), anOffer(label = text(EN to "Glass"), volumeMl = 150)),
            )

        // when
        val (checked, created) = refusedByBoth(listing)

        // then
        checked.errors shouldContainExactly created.errors
        checked.errors shouldContainExactly
            listOf(unused("name.en", EN), unused("offers[1].label.en", EN))
    }

    @Test
    fun `refuses two offers alike, and more than 20, as create does, on the offers`() {
        // given
        val alike = NewListing(null, null, listOf(anOffer(), anOffer()))
        val tooMany = NewListing(null, null, (1..21).map { anOffer(volumeMl = it) })

        // when
        val (twiceChecked, twiceCreated) = refusedByBoth(alike)
        val (overChecked, overCreated) = refusedByBoth(tooMany)

        // then
        twiceChecked.errors shouldContainExactly twiceCreated.errors
        twiceChecked.errors shouldContainExactly
            listOf(FieldError("offers", ErrorCode(ListingErrors.OFFER_DUPLICATE)))
        overChecked.errors shouldContainExactly overCreated.errors
        overChecked.errors shouldContainExactly
            listOf(
                FieldError("offers", ErrorCode(ListingErrors.OFFERS_TOO_MANY), mapOf("max" to 20)),
            )
    }

    @Test
    fun `refuses values before what spans the listing, as create does`() {
        // given
        val listing =
            NewListing(text(EN to "Red"), null, listOf(anOffer(units = 0), anOffer(units = 0)))

        // when
        val (checked, created) = refusedByBoth(listing)

        // then
        checked.errors shouldContainExactly created.errors
        checked.errors shouldContainExactly
            listOf(
                FieldError("offers[0].units", ErrorCode(ListingErrors.OFFER_UNITS_INVALID)),
                FieldError("offers[1].units", ErrorCode(ListingErrors.OFFER_UNITS_INVALID)),
            )
    }

    @Test
    fun `accepts what create accepts, and writes nothing`() {
        // given
        val account = anAccount()
        val listing =
            NewListing(
                name = text(PT to "Quinta do Vale", EN to "Valley Estate"),
                description = text(PT to "Encorpado"),
                offers = listOf(anOffer(), anOffer(label = text(PT to "Copo"), volumeMl = 150)),
            )

        // when
        calls.inAccount(account) { api.check(account, listing, BOTH) }

        // then
        TABLES.forEach { rows.idsIn(account, it).shouldBeEmpty() }
        calls.inAccount(account) { api.create(account, listing, BOTH) }
        rows.idsIn(account, "listing").size shouldBe 1
    }

    @Test
    fun `leaves the caller's transaction to commit what it writes after a refusal`() {
        // given
        val account = anAccount()
        val refused = NewListing(text(EN to "Red"), null, listOf(anOffer(), anOffer()))
        val accepted = NewListing(text(PT to "Tinto"), null, listOf(anOffer()))

        // when
        val created =
            calls.inAccount(account) {
                shouldThrow<Invalid> { api.check(account, refused, Languages.DEFAULT) }
                api.create(account, accepted, Languages.DEFAULT)
            }

        // then
        rows.idsIn(account, "listing") shouldBe setOf(created.id.value)
    }

    private fun refusedByBoth(listing: NewListing): Pair<Invalid, Invalid> {
        val account = anAccount()
        val checked =
            shouldThrow<Invalid> {
                calls.inAccount(account) { api.check(account, listing, Languages.DEFAULT) }
            }
        val created =
            shouldThrow<Invalid> {
                calls.inAccount(account) { api.create(account, listing, Languages.DEFAULT) }
            }
        return checked to created
    }

    private fun anOffer(
        label: TranslatedText? = null,
        volumeMl: Int? = 750,
        units: Int = 1,
        cents: Long = 1250,
    ) = NewOffer(
        label,
        volumeMl?.let { Quantity.of(it, QuantityUnit.ML) },
        units,
        Money.euros(cents),
    )

    private fun text(
        vararg values: Pair<Language, String>,
        max: Int = 80,
    ): TranslatedText =
        checkNotNull(TranslatedText.of(mapOf(*values), max, ListingErrors.LABEL_TOO_LONG))

    private fun unused(
        field: String,
        language: Language,
    ) = FieldError(
        field,
        ErrorCode(ListingErrors.LANGUAGE_UNUSED),
        mapOf("language" to language.key),
    )

    private fun anAccount() = AccountId(UUID.randomUUID())

    private companion object {
        val BOTH = Languages.of(listOf(PT, EN))
        val TABLES = listOf("listing", "offer", "text", "translation")
    }
}
