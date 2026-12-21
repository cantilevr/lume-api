package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.adapter.security.SessionCookie
import com.lumeserve.api.identity.internal.core.application.command.ChangeMyLanguage
import com.lumeserve.api.identity.internal.core.application.command.RequestSignInLink
import com.lumeserve.api.identity.internal.core.application.command.SignIn
import com.lumeserve.api.identity.internal.core.application.command.SignOut
import com.lumeserve.api.identity.internal.core.application.query.GetMe
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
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
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.PersonId
import com.lumeserve.api.shared.SharedErrors
import io.swagger.v3.oas.annotations.Parameter
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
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
        dispatcher.send(
            RequestSignInLink.Command(
                checkNotNull(email),
                request.authorization?.let(::AuthorizationId),
            ),
        )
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

    @GetMapping("/identity/me", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(GetMe.Query::class)
    fun getMe(): MeResponse = MeResponse.of(dispatcher.ask(GetMe.Query(signedInPerson())))

    @PatchMapping("/identity/me", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ChangeMyLanguage.Command::class)
    @Refuses(SharedErrors.LANGUAGE_REQUIRED, SharedErrors.LANGUAGE_INVALID)
    fun changeMe(
        @RequestBody request: ChangeMeRequest,
    ): MeResponse {
        val person = signedInPerson()
        val fields = Fields()
        val language = fields.change("language", request.language) { Language.of(it) }
        fields.orThrow()
        return MeResponse.of(
            dispatcher.send(ChangeMyLanguage.Command(person, checkNotNull(language))),
        )
    }

    private fun signedInPerson(): PersonId =
        (CurrentCall.get().actor as? PersonActor)?.person
            ?: throw Unauthenticated(PlatformErrors.AUTH_REQUIRED)
}
