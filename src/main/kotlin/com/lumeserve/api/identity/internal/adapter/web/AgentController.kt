package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.command.DenyAuthorization
import com.lumeserve.api.identity.internal.core.application.query.GetAuthorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class AgentController(
    private val dispatcher: Dispatcher,
) {
    @GetMapping("/identity/authorizations/{id}", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(GetAuthorization.Query::class)
    @Refuses(
        IdentityErrors.AUTHORIZATION_NOT_FOUND,
        IdentityErrors.AUTHORIZATION_EXPIRED,
        IdentityErrors.AUTHORIZATION_ANSWERED,
    )
    fun getAuthorization(
        @PathVariable id: String,
    ): AuthorizationResponse =
        AuthorizationResponse.of(dispatcher.ask(GetAuthorization.Query(authorizationOf(id))))

    @PostMapping(
        "/identity/authorizations/{id}/denial",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(DenyAuthorization.Command::class)
    @Refuses(
        IdentityErrors.AUTHORIZATION_NOT_FOUND,
        IdentityErrors.AUTHORIZATION_EXPIRED,
        IdentityErrors.AUTHORIZATION_ANSWERED,
    )
    fun denyAuthorization(
        @PathVariable id: String,
    ): RedirectResponse =
        RedirectResponse(dispatcher.send(DenyAuthorization.Command(authorizationOf(id))))

    private fun authorizationOf(id: String): AuthorizationId {
        val uuid =
            try {
                UUID.fromString(id).takeIf { it.toString() == id.lowercase() }
            } catch (_: IllegalArgumentException) {
                null
            }
        return AuthorizationId(uuid ?: throw NotFound(IdentityErrors.AUTHORIZATION_NOT_FOUND))
    }
}
