package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.events.SignInLinkRequested
import com.lumeserve.api.shared.AccountId
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.event.TransactionalEventListener
import java.util.concurrent.CopyOnWriteArrayList

@TestComponent
class RequestedLinks {
    private val published = CopyOnWriteArrayList<SignInLinkRequested>()

    @TransactionalEventListener
    fun on(event: SignInLinkRequested) {
        published += event
    }

    fun latestIn(account: AccountId): SignInLinkRequested? =
        published.lastOrNull {
            it.account ==
                account
        }
}
