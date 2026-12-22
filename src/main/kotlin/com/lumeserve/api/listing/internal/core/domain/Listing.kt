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
        content: ListingContent,
        languages: Languages,
    ): Boolean {
        refuseAny(
            languageErrors(content.name, content.description, languages) +
                offersErrors(content.offers),
        )
        val renamed = rename(content.name, languages)
        val described = changeDescription(content.description, languages)
        val offered = changeOffers(content.offers)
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

    fun changeOffers(offers: List<Offer>): Boolean {
        refuseAny(offersErrors(offers))
        val changed = offers.map(::kept)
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

    private fun kept(offer: Offer): Offer =
        this.offers.find(offer::isLike)?.let {
            Offer.of(it.id, offer.quantity, offer.units, offer.price)
        } ?: offer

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
                languageErrors(content.name, content.description, languages) +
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
            languages: Languages,
        ): List<FieldError> =
            unused("name", name, languages) + unused("description", description, languages)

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
