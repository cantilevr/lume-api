package com.lumeserve.api.listing

import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ListingRulesTest {
    @Test
    fun `the codes are every code listing refuses with`() {
        // when
        val codes = constants(ListingCodes)

        // then
        codes shouldBe constants(ListingErrors)
    }

    @Test
    fun `the rules are the domain's limits`() {
        // when, then
        ListingRules.NAME_MAX shouldBe Listing.NAME_MAX
        ListingRules.DESCRIPTION_MAX shouldBe Listing.DESCRIPTION_MAX
        ListingRules.LABEL_MAX shouldBe Offer.LABEL_MAX
        ListingRules.OFFERS_MAX shouldBe Listing.OFFERS_MAX
    }

    private fun constants(holder: Any): Map<String, Any?> =
        holder.javaClass.declaredFields
            .filter {
                java.lang.reflect.Modifier
                    .isStatic(it.modifiers) &&
                    it.type == String::class.java
            }.associate { it.name to it.get(null) }
}
