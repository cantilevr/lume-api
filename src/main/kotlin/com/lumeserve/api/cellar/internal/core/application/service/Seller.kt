package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountSummary
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language

data class Seller(
    val account: AccountId,
    val details: AccountSummary,
) {
    /** The first of the seller's languages in [accepted], else its main one: what a public view is in. */
    fun languageFor(accepted: List<Language>): Language {
        val languages = details.languages
        return accepted.firstOrNull { languages.has(it) } ?: languages.main
    }
}
