package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.command.AllowAuthorization
import com.lumeserve.api.identity.internal.core.application.command.DenyAuthorization
import com.lumeserve.api.identity.internal.core.application.command.DisconnectAgent
import com.lumeserve.api.identity.internal.core.application.query.GetAuthorization
import com.lumeserve.api.identity.internal.core.application.query.ListAgents
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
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
        @PathVariable id: UUID,
    ): AuthorizationResponse =
        AuthorizationResponse.of(dispatcher.ask(GetAuthorization.Query(AuthorizationId(id))))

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
        @PathVariable id: UUID,
    ): RedirectResponse =
        RedirectResponse(dispatcher.send(DenyAuthorization.Command(AuthorizationId(id))))

    @PostMapping(
        "/accounts/{accountId}/identity/agents",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @ResponseStatus(HttpStatus.CREATED)
    @Sends(AllowAuthorization.Command::class)
    @Refuses(
        IdentityErrors.AUTHORIZATION_NOT_FOUND,
        IdentityErrors.AUTHORIZATION_EXPIRED,
        IdentityErrors.AUTHORIZATION_ANSWERED,
    )
    fun allowAuthorization(
        @PathVariable accountId: UUID,
        @RequestBody request: AllowAuthorizationRequest,
    ): RedirectResponse {
        val command =
            AllowAuthorization.Command(
                AccountId(accountId),
                AuthorizationId(request.authorization),
                signedInPerson(),
            )
        return RedirectResponse(dispatcher.send(command).redirectTo)
    }

    @GetMapping(
        "/accounts/{accountId}/identity/agents",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(ListAgents.Query::class)
    fun listAgents(
        @PathVariable accountId: UUID,
    ): List<AgentResponse> =
        dispatcher.ask(ListAgents.Query(AccountId(accountId))).map(AgentResponse::of)

    @DeleteMapping("/accounts/{accountId}/identity/agents/{connectionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Sends(DisconnectAgent.Command::class)
    @Refuses(IdentityErrors.AGENT_NOT_FOUND)
    fun disconnectAgent(
        @PathVariable accountId: UUID,
        @PathVariable connectionId: UUID,
    ) = dispatcher.send(
        DisconnectAgent.Command(AccountId(accountId), ConnectionId(connectionId)),
    )

    private fun signedInPerson(): PersonId =
        (CurrentCall.get().actor as? PersonActor)?.person
            ?: throw Unauthenticated(PlatformErrors.AUTH_REQUIRED)
}
