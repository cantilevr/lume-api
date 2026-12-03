package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.command.RequestSignInLink
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.SharedErrors
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
class IdentityController(
    private val dispatcher: Dispatcher,
) {
    @PostMapping("/identity/sign-in-links")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Sends(RequestSignInLink.Command::class)
    @Refuses(
        SharedErrors.EMAIL_REQUIRED,
        SharedErrors.EMAIL_TOO_LONG,
        SharedErrors.EMAIL_INVALID,
        IdentityErrors.EMAIL_UNKNOWN,
        IdentityErrors.LINK_TOO_SOON,
    )
    fun requestSignInLink(
        @RequestBody request: RequestSignInLinkRequest,
    ) {
        val fields = Fields()
        val email = fields.field("email") { Email.of(request.email) }
        fields.orThrow()
        dispatcher.send(RequestSignInLink.Command(checkNotNull(email)))
    }
}
