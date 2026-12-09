package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import java.time.Instant

class Listing(
    val id: ListingId,
    val account: AccountId,
    val name: TranslatedText?,
    val description: TranslatedText?,
    val photo: FileKey?,
    val offers: List<Offer>,
    val createdAt: Instant,
    val version: Long,
) {
    companion object {
        const val NAME_MAX = 120
        const val DESCRIPTION_MAX = 2000
        const val OFFERS_MAX = 20

        fun create(
            id: ListingId,
            account: AccountId,
            content: ListingContent,
            languages: Languages,
            now: Instant,
        ): Listing {
            refuseAny(languageErrors(content, languages) + offersErrors(content.offers))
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
            content: ListingContent,
            languages: Languages,
        ): List<FieldError> =
            unused("name", content.name, languages) +
                unused("description", content.description, languages) +
                content.offers.flatMapIndexed { i, offer ->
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
