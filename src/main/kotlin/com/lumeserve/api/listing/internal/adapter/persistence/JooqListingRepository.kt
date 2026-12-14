package com.lumeserve.api.listing.internal.adapter.persistence

import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.records.ListingRecord
import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.records.OfferRecord
import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.references.LISTING_
import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.references.OFFER
import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.references.TEXT
import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.references.TRANSLATION
import com.lumeserve.api.listing.internal.core.application.port.ListingRepository
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.Quantity
import com.lumeserve.api.listing.internal.core.domain.QuantityUnit
import com.lumeserve.api.listing.internal.core.domain.TranslatedText
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Currency
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import com.lumeserve.api.shared.TextId
import org.jooq.DSLContext
import org.jooq.impl.DSL.boolAnd
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JooqListingRepository(
    private val db: DSLContext,
) : ListingRepository {
    override fun find(
        account: AccountId,
        id: ListingId,
    ): Listing? = findAll(account, listOf(id)).singleOrNull()

    override fun findAll(
        account: AccountId,
        ids: List<ListingId>,
    ): List<Listing> {
        if (ids.isEmpty()) return emptyList()
        val keys = ids.map { it.value }
        val listings =
            db
                .selectFrom(LISTING_)
                .where(LISTING_.ACCOUNT_ID.eq(account.value))
                .and(LISTING_.ID.`in`(keys))
                .fetch()
        val offers =
            db
                .selectFrom(OFFER)
                .where(OFFER.ACCOUNT_ID.eq(account.value))
                .and(OFFER.LISTING_ID.`in`(keys))
                .orderBy(OFFER.LISTING_ID, OFFER.POSITION)
                .fetchGroups(OFFER.LISTING_ID)
        val texts =
            Texts(
                translationsOf(
                    account,
                    listings.flatMap { listOfNotNull(it.nameTextId, it.descriptionTextId) } +
                        offers.values.flatten().mapNotNull { it.labelTextId },
                ),
            )
        val found =
            listings.associate { row ->
                row.id to listingOf(row, offers[row.id].orEmpty(), texts)
            }
        return keys.mapNotNull { found[it] }
    }

    override fun insert(listing: Listing) {
        insertText(listing.account, listing.name)
        insertText(listing.account, listing.description)
        db
            .insertInto(LISTING_)
            .set(LISTING_.ACCOUNT_ID, listing.account.value)
            .set(LISTING_.ID, listing.id.value)
            .set(LISTING_.NAME_TEXT_ID, listing.name?.id?.value)
            .set(LISTING_.DESCRIPTION_TEXT_ID, listing.description?.id?.value)
            .set(LISTING_.PHOTO_KEY, listing.photo?.value)
            .set(LISTING_.CREATED_AT, listing.createdAt)
            .set(LISTING_.VERSION, listing.version)
            .execute()
        listing.offers.forEachIndexed { position, offer ->
            insertOffer(listing, position, offer)
        }
    }

    override fun update(listing: Listing): Boolean {
        val stored =
            checkNotNull(find(listing.account, listing.id)) { "${listing.id} doesn't exist" }
        if (stored.version != listing.version) return false
        writeText(listing.account, stored.name, listing.name)
        writeText(listing.account, stored.description, listing.description)
        val updated =
            db
                .update(LISTING_)
                .set(LISTING_.NAME_TEXT_ID, listing.name?.id?.value)
                .set(LISTING_.DESCRIPTION_TEXT_ID, listing.description?.id?.value)
                .set(LISTING_.PHOTO_KEY, listing.photo?.value)
                .set(LISTING_.VERSION, LISTING_.VERSION.plus(1))
                .where(LISTING_.ACCOUNT_ID.eq(listing.account.value))
                .and(LISTING_.ID.eq(listing.id.value))
                .and(LISTING_.VERSION.eq(listing.version))
                .execute()
        check(updated == 1) { "${listing.id} moved on while it was being written" }
        writeOffers(listing, stored.offers)
        dropText(listing.account, stored.name, listing.name)
        dropText(listing.account, stored.description, listing.description)
        return true
    }

    override fun photoKeys(account: AccountId): Set<FileKey> =
        db
            .select(LISTING_.PHOTO_KEY)
            .from(LISTING_)
            .where(LISTING_.ACCOUNT_ID.eq(account.value))
            .and(LISTING_.PHOTO_KEY.isNotNull)
            .fetch(LISTING_.PHOTO_KEY)
            .map { FileKey(checkNotNull(it)) }
            .toSet()

    override fun nameOnlyIn(
        account: AccountId,
        languages: Languages,
    ): List<ListingId> =
        db
            .select(LISTING_.ID)
            .from(LISTING_)
            .join(TRANSLATION)
            .on(TRANSLATION.ACCOUNT_ID.eq(LISTING_.ACCOUNT_ID))
            .and(TRANSLATION.TEXT_ID.eq(LISTING_.NAME_TEXT_ID))
            .where(LISTING_.ACCOUNT_ID.eq(account.value))
            .groupBy(LISTING_.ID)
            .having(boolAnd(TRANSLATION.LANGUAGE.`in`(languages.values.map { it.key })))
            .fetch(LISTING_.ID)
            .map { ListingId(checkNotNull(it)) }

    override fun delete(listing: Listing) {
        db
            .deleteFrom(LISTING_)
            .where(LISTING_.ACCOUNT_ID.eq(listing.account.value))
            .and(LISTING_.ID.eq(listing.id.value))
            .execute()
        deleteTexts(
            listing.account,
            listOfNotNull(listing.name, listing.description) +
                listing.offers.mapNotNull { it.label },
        )
    }

    private fun writeOffers(
        listing: Listing,
        stored: List<Offer>,
    ) {
        val held = stored.withIndex().associateBy { it.value.id }
        listing.offers.forEachIndexed { position, offer ->
            val old = held[offer.id]
            when {
                old == null -> {
                    insertOffer(listing, position, offer)
                }

                old.value != offer || old.index != position -> {
                    updateOffer(listing.account, position, old.value, offer)
                }
            }
        }
        val kept = listing.offers.map { it.id }.toSet()
        val dropped = stored.filterNot { it.id in kept }
        if (dropped.isNotEmpty()) {
            db
                .deleteFrom(OFFER)
                .where(OFFER.ACCOUNT_ID.eq(listing.account.value))
                .and(OFFER.ID.`in`(dropped.map { it.id.value }))
                .execute()
            deleteTexts(listing.account, dropped.mapNotNull { it.label })
        }
    }

    private fun updateOffer(
        account: AccountId,
        position: Int,
        old: Offer,
        offer: Offer,
    ) {
        writeText(account, old.label, offer.label)
        db
            .update(OFFER)
            .set(OFFER.POSITION, position.toShort())
            .set(OFFER.LABEL_TEXT_ID, offer.label?.id?.value)
            .set(OFFER.QUANTITY_AMOUNT, offer.quantity?.amount)
            .set(OFFER.QUANTITY_UNIT, offer.quantity?.unit?.name)
            .set(OFFER.UNITS, offer.units)
            .set(OFFER.PRICE_CENTS, offer.price.cents)
            .set(OFFER.PRICE_CURRENCY, offer.price.currency.name)
            .where(OFFER.ACCOUNT_ID.eq(account.value))
            .and(OFFER.ID.eq(offer.id.value))
            .execute()
        dropText(account, old.label, offer.label)
    }

    private fun writeText(
        account: AccountId,
        old: TranslatedText?,
        text: TranslatedText?,
    ) {
        if (text == null || text == old) return
        if (text.id == old?.id) {
            db
                .deleteFrom(TRANSLATION)
                .where(TRANSLATION.ACCOUNT_ID.eq(account.value))
                .and(TRANSLATION.TEXT_ID.eq(text.id.value))
                .execute()
            insertTranslations(account, text)
        } else {
            insertText(account, text)
        }
    }

    private fun dropText(
        account: AccountId,
        old: TranslatedText?,
        text: TranslatedText?,
    ) {
        if (old != null && old.id != text?.id) deleteTexts(account, listOf(old))
    }

    private fun deleteTexts(
        account: AccountId,
        texts: List<TranslatedText>,
    ) {
        if (texts.isEmpty()) return
        db
            .deleteFrom(TEXT)
            .where(TEXT.ACCOUNT_ID.eq(account.value))
            .and(TEXT.ID.`in`(texts.map { it.id.value }))
            .execute()
    }

    private fun insertOffer(
        listing: Listing,
        position: Int,
        offer: Offer,
    ) {
        insertText(listing.account, offer.label)
        db
            .insertInto(OFFER)
            .set(OFFER.ACCOUNT_ID, listing.account.value)
            .set(OFFER.ID, offer.id.value)
            .set(OFFER.LISTING_ID, listing.id.value)
            .set(OFFER.POSITION, position.toShort())
            .set(OFFER.LABEL_TEXT_ID, offer.label?.id?.value)
            .set(OFFER.QUANTITY_AMOUNT, offer.quantity?.amount)
            .set(OFFER.QUANTITY_UNIT, offer.quantity?.unit?.name)
            .set(OFFER.UNITS, offer.units)
            .set(OFFER.PRICE_CENTS, offer.price.cents)
            .set(OFFER.PRICE_CURRENCY, offer.price.currency.name)
            .execute()
    }

    private fun insertText(
        account: AccountId,
        text: TranslatedText?,
    ) {
        if (text == null) return
        db
            .insertInto(TEXT)
            .set(TEXT.ACCOUNT_ID, account.value)
            .set(TEXT.ID, text.id.value)
            .execute()
        insertTranslations(account, text)
    }

    private fun insertTranslations(
        account: AccountId,
        text: TranslatedText,
    ) {
        text.values.forEach { (language, value) ->
            db
                .insertInto(TRANSLATION)
                .set(TRANSLATION.ACCOUNT_ID, account.value)
                .set(TRANSLATION.TEXT_ID, text.id.value)
                .set(TRANSLATION.LANGUAGE, language.key)
                .set(TRANSLATION.VALUE, value)
                .execute()
        }
    }

    private fun translationsOf(
        account: AccountId,
        texts: List<UUID>,
    ): Map<UUID, Map<Language, String>> =
        db
            .select(TRANSLATION.TEXT_ID, TRANSLATION.LANGUAGE, TRANSLATION.VALUE)
            .from(TRANSLATION)
            .where(TRANSLATION.ACCOUNT_ID.eq(account.value))
            .and(TRANSLATION.TEXT_ID.`in`(texts))
            .fetchGroups({ checkNotNull(it.value1()) }, { it })
            .mapValues { (_, rows) ->
                rows.associate { (_, language, value) ->
                    Language.of(language) to
                        checkNotNull(value)
                }
            }

    private fun listingOf(
        row: ListingRecord,
        offers: List<OfferRecord>,
        texts: Texts,
    ): Listing =
        Listing(
            ListingId(row.id),
            AccountId(row.accountId),
            texts.of(row.nameTextId, Listing.NAME_MAX, ListingErrors.NAME_TOO_LONG),
            texts.of(
                row.descriptionTextId,
                Listing.DESCRIPTION_MAX,
                ListingErrors.DESCRIPTION_TOO_LONG,
            ),
            row.photoKey?.let(::FileKey),
            offers.map { offerOf(it, texts) },
            row.createdAt,
            row.version,
        )

    private fun offerOf(
        row: OfferRecord,
        texts: Texts,
    ): Offer =
        Offer.of(
            OfferId(row.id),
            texts.of(row.labelTextId, Offer.LABEL_MAX, ListingErrors.LABEL_TOO_LONG),
            row.quantityAmount?.let { amount ->
                Quantity.of(amount, QuantityUnit.valueOf(checkNotNull(row.quantityUnit)))
            },
            row.units,
            Money.of(row.priceCents, Currency.valueOf(row.priceCurrency)),
        )

    private class Texts(
        private val translations: Map<UUID, Map<Language, String>>,
    ) {
        fun of(
            id: UUID?,
            max: Int,
            tooLong: String,
        ): TranslatedText? =
            id?.let {
                checkNotNull(TranslatedText.of(TextId(it), translations[it], max, tooLong)) {
                    "${TextId(it)} has no translation"
                }
            }
    }
}
