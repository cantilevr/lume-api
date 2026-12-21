package com.lumeserve.api.cellar.internal.adapter.mcp

internal const val WINE_TERMS =
    "A wine is added as a draft, which only the seller sees, and is published apart; " +
        "`missing` names what a draft still needs before it can be published. `name`, `notes` " +
        "and each offer's `label` hold one text per language. Only the account's languages, " +
        "which account_get_account answers, are shown and may be written; a text in a language " +
        "the account has since removed is still answered, but hidden from buyers and in " +
        "Console. `alcohol` is in tenths of a percent (135 is 13.5%), and an offer's price is " +
        "in whole cents with its currency, VAT included."
