package com.lumeserve.api.listing.testing

import com.lumeserve.api.listing.internal.core.application.port.ListingRepository
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.ListingContent
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.Quantity
import com.lumeserve.api.listing.internal.core.domain.QuantityUnit
import com.lumeserve.api.listing.internal.core.domain.TranslatedText
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import com.lumeserve.api.shared.TextId
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@TestComponent
class ListingBuilder(
    private val listings: ListingRepository,
    private val command: FixtureCommand,
    private val clock: Clock,
) {
    @Transactional
    @Suppress("LongParameterList")
    fun aListing(
        @InAccount account: AccountId,
        name: TranslatedText? = aText(Language.PT to "Vinho ${UUID.randomUUID()}"),
        description: TranslatedText? = null,
        offers: List<Offer> = listOf(anOffer()),
        languages: Languages = Languages.DEFAULT,
        photo: FileKey? = null,
    ): Listing {
        command.logUnlessRunning(account)
        val listing =
            Listing.create(
                ListingId.new(clock),
                account,
                ListingContent(name, description, offers),
                languages,
                clock.instant(),
            )
        photo?.let(listing::changePhoto)
        listings.insert(listing)
        return listing
    }

    @Transactional
    fun save(
        @InAccount account: AccountId,
        listing: Listing,
    ): Boolean {
        command.logUnlessRunning(account)
        return listings.update(listing)
    }

    @Transactional
    fun delete(
        @InAccount account: AccountId,
        listing: Listing,
    ) {
        command.logUnlessRunning(account)
        listings.delete(listing)
    }

    @Transactional(readOnly = true)
    fun load(
        @InAccount account: AccountId,
        id: ListingId,
    ): Listing? = listings.find(account, id)

    @Transactional(readOnly = true)
    fun loadAll(
        @InAccount account: AccountId,
        ids: List<ListingId>,
    ): List<Listing> = listings.findAll(account, ids)

    fun aText(vararg values: Pair<Language, String>): TranslatedText =
        checkNotNull(
            TranslatedText.of(
                TextId.new(clock),
                mapOf(*values),
                Offer.LABEL_MAX,
                ListingErrors.LABEL_TOO_LONG,
            ),
        )

    fun anOffer(
        label: TranslatedText? = null,
        volumeMl: Int? = 750,
        units: Int = 1,
        cents: Long = 1250,
    ): Offer =
        Offer.of(
            OfferId.new(clock),
            label,
            volumeMl?.let { Quantity.of(it, QuantityUnit.ML) },
            units,
            Money.euros(cents),
        )
}
