package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.adapter.security.SessionCookie
import com.lumeserve.api.identity.internal.core.application.command.RequestSignInLink
import com.lumeserve.api.identity.internal.core.application.command.SignIn
import com.lumeserve.api.identity.internal.core.application.command.SignOut
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.SharedErrors
import io.swagger.v3.oas.annotations.Parameter
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
class IdentityController(
    private val dispatcher: Dispatcher,
    private val cookie: SessionCookie,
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

    @PostMapping("/identity/sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Sends(SignIn.Command::class)
    @Refuses(IdentityErrors.LINK_INVALID)
    fun signIn(
        @RequestBody request: SignInRequest,
        @Parameter(hidden = true)
        @RequestHeader(HttpHeaders.USER_AGENT, required = false)
        userAgent: String?,
        response: HttpServletResponse,
    ) {
        val token = Token.parse(request.token) ?: throw Unauthenticated(IdentityErrors.LINK_INVALID)
        val replacing = (CurrentCall.get().actor as? PersonActor)?.session
        val opened = dispatcher.send(SignIn.Command(token, userAgent.orEmpty(), replacing))
        response.setHeader(HttpHeaders.SET_COOKIE, cookie.opened(opened.token))
    }

    @DeleteMapping("/identity/sessions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Sends(SignOut.Command::class)
    fun signOut(response: HttpServletResponse) {
        val actor = CurrentCall.get().actor as? PersonActor
        val session = actor?.session ?: throw Unauthenticated(PlatformErrors.AUTH_REQUIRED)
        dispatcher.send(SignOut.Command(session))
        response.setHeader(HttpHeaders.SET_COOKIE, cookie.cleared())
    }
}
