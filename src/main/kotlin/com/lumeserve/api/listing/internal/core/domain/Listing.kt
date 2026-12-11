package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileRules
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.OfferId
import java.time.Instant

class Listing(
    val id: ListingId,
    val account: AccountId,
    name: TranslatedText?,
    description: TranslatedText?,
    photo: FileKey?,
    offers: List<Offer>,
    val createdAt: Instant,
    val version: Long,
) {
    var name = name
        private set

    var description = description
        private set

    var offers = offers
        private set

    var photo = photo
        private set

    fun change(
        edit: ListingEdit,
        languages: Languages,
    ): Boolean {
        val offers = edit.offers.map { it.offer }
        refuseAny(
            languageErrors(edit.name, edit.description, offers, languages) +
                offerIdErrors(edit.offers) +
                offersErrors(offers),
        )
        val renamed = rename(edit.name, languages)
        val described = changeDescription(edit.description, languages)
        val offered = changeOffers(edit.offers, languages)
        return renamed || described || offered
    }

    fun rename(
        name: TranslatedText?,
        languages: Languages,
    ): Boolean {
        refuseAny(unused("name", name, languages))
        val kept = TranslatedText.keeping(name, this.name, languages)
        if (kept == this.name) return false
        this.name = kept
        return true
    }

    fun changeDescription(
        description: TranslatedText?,
        languages: Languages,
    ): Boolean {
        refuseAny(unused("description", description, languages))
        val kept = TranslatedText.keeping(description, this.description, languages)
        if (kept == this.description) return false
        this.description = kept
        return true
    }

    fun changeOffers(
        offers: List<EditedOffer>,
        languages: Languages,
    ): Boolean {
        val given = offers.map { it.offer }
        refuseAny(labelErrors(given, languages) + offerIdErrors(offers) + offersErrors(given))
        val held = this.offers.associateBy { it.id }
        val changed = offers.map { kept(it, held, languages) }
        if (changed == this.offers) return false
        this.offers = changed
        return true
    }

    fun changePhoto(key: FileKey): Boolean {
        if (key == photo) return false
        photo = key
        return true
    }

    fun removePhoto(): Boolean {
        if (photo == null) return false
        photo = null
        return true
    }

    private fun kept(
        edited: EditedOffer,
        held: Map<OfferId, Offer>,
        languages: Languages,
    ): Offer {
        val offer = edited.offer
        val old =
            when (edited) {
                is EditedOffer.Kept -> held.getValue(offer.id)
                is EditedOffer.Added -> null
            }
        return Offer.of(
            offer.id,
            TranslatedText.keeping(offer.label, old?.label, languages),
            offer.quantity,
            offer.units,
            offer.price,
        )
    }

    private fun offerIdErrors(offers: List<EditedOffer>): List<FieldError> {
        val held = this.offers.map { it.id }.toSet()
        val seen = mutableSetOf<OfferId>()
        return offers.mapIndexedNotNull { i, edited ->
            when (edited) {
                is EditedOffer.Added -> null
                is EditedOffer.Kept -> keptIdError(edited.offer.id, held, seen)
            }?.let { FieldError("offers[$i].id", ErrorCode(it)) }
        }
    }

    private fun keptIdError(
        id: OfferId,
        held: Set<OfferId>,
        seen: MutableSet<OfferId>,
    ): String? =
        when {
            id !in held -> ListingErrors.OFFER_NOT_FOUND
            !seen.add(id) -> ListingErrors.OFFER_REPEATED
            else -> null
        }

    companion object {
        const val NAME_MAX = 120
        const val DESCRIPTION_MAX = 2000
        const val OFFERS_MAX = 20

        val PHOTO_RULES =
            FileRules(
                types = setOf(FileType.PNG, FileType.JPEG, FileType.WEBP),
                maxSize = 5L * 1024 * 1024,
                wrongType = ListingErrors.PHOTO_WRONG_TYPE,
                tooLarge = ListingErrors.PHOTO_TOO_LARGE,
                notUploaded = ListingErrors.PHOTO_NOT_UPLOADED,
            )

        fun create(
            id: ListingId,
            account: AccountId,
            content: ListingContent,
            languages: Languages,
            now: Instant,
        ): Listing {
            refuseAny(
                languageErrors(content.name, content.description, content.offers, languages) +
                    offersErrors(content.offers),
            )
            return Listing(
                id,
                account,
                content.name,
                content.description,
                photo = null,
                content.offers,
                now,
                version = 0,
            )
        }

        private fun languageErrors(
            name: TranslatedText?,
            description: TranslatedText?,
            offers: List<Offer>,
            languages: Languages,
        ): List<FieldError> =
            unused("name", name, languages) +
                unused("description", description, languages) +
                labelErrors(offers, languages)

        private fun labelErrors(
            offers: List<Offer>,
            languages: Languages,
        ): List<FieldError> =
            offers.flatMapIndexed { i, offer ->
                unused("offers[$i].label", offer.label, languages)
            }

        private fun unused(
            field: String,
            text: TranslatedText?,
            languages: Languages,
        ): List<FieldError> =
            text
                ?.languages
                .orEmpty()
                .filterNot { languages.has(it) }
                .map {
                    FieldError(
                        "$field.${it.key}",
                        ErrorCode(ListingErrors.LANGUAGE_UNUSED),
                        mapOf("language" to it.key),
                    )
                }

        private fun offersErrors(offers: List<Offer>): List<FieldError> =
            listOfNotNull(
                offersError(ListingErrors.OFFERS_TOO_MANY, mapOf("max" to OFFERS_MAX))
                    .takeIf { offers.size > OFFERS_MAX },
                offersError(ListingErrors.OFFER_DUPLICATE).takeIf { hasDuplicate(offers) },
            )

        private fun hasDuplicate(offers: List<Offer>): Boolean =
            offers.withIndex().any { (i, offer) -> offers.drop(i + 1).any(offer::isLike) }

        private fun offersError(
            code: String,
            params: Map<String, Any?> = emptyMap(),
        ) = FieldError("offers", ErrorCode(code), params)

        private fun refuseAny(errors: List<FieldError>) {
            if (errors.isNotEmpty()) throw Invalid(errors)
        }
    }
}
