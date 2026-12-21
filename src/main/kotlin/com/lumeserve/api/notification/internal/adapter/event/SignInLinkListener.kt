package com.lumeserve.api.notification.internal.adapter.event

import com.lumeserve.api.identity.events.SignInLinkRequested
import com.lumeserve.api.notification.internal.core.application.command.SendSignInEmail
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.event.Listener
import org.springframework.stereotype.Component

@Component
class SignInLinkListener(
    private val dispatcher: Dispatcher,
) {
    @Listener(NAME)
    fun on(event: SignInLinkRequested) {
        dispatcher.send(
            SendSignInEmail.Command(
                event.person,
                event.link,
                event.purpose,
                event.account,
                event.authorization,
            ),
        )
    }

    companion object {
        const val NAME = "notification:send-sign-in-email"
    }
}
