package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.application.port.OAuthClientRepository
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationStore
import com.lumeserve.api.identity.internal.core.application.service.ResolvedClient
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.CodeVerifier
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.platform.command.OutsideAccount
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@TestComponent
class AgentBuilder(
    private val clients: OAuthClientRepository,
    private val authorizations: AuthorizationStore,
    private val clock: Clock,
) {
    @Transactional
    @OutsideAccount
    fun aClient(
        kind: OAuthClientKind = OAuthClientKind.REGISTERED,
        redirectUris: List<RedirectUri> = listOf(RedirectUri.of("https://agent.example/callback")),
        name: ClientName = ClientName.of("Test agent"),
    ): OAuthClient =
        when (kind) {
            OAuthClientKind.REGISTERED -> {
                OAuthClient.register(name, redirectUris, clock.instant())
            }

            OAuthClientKind.METADATA_DOCUMENT -> {
                OAuthClient.fromDocument(
                    ClientIdentifier.parse("https://agent.example/${UUID.randomUUID()}.json"),
                    name,
                    redirectUris,
                    clock.instant(),
                )
            }
        }.also(clients::insert)

    fun aPendingAuthorization(
        client: OAuthClient,
        redirectUri: RedirectUri = client.redirectUris.first(),
        verifier: CodeVerifier = Pkce.aVerifier(),
        state: String? = null,
        fetched: Boolean = false,
    ): PendingAuthorization =
        PendingAuthorization(
            authorizations.start(
                ResolvedClient(client, fetched),
                redirectUri,
                Pkce.challengeOf(verifier),
                state,
            ),
            verifier,
        )
}
