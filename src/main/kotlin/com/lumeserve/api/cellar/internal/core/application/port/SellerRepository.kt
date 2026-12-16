package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.shared.AccountId

/** What List the sellers reads across every account, the one read in cellar that doesn't take the account. */
interface SellerRepository {
    /** Which of [accounts] have a published wine; only an `@EveryAccount` transaction sees them. */
    fun withPublished(accounts: Set<AccountId>): Set<AccountId>
}
