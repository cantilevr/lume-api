package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.application.port.ClientMetadataFetcher
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Refused
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.ConcurrentHashMap

@TestComponent
@Primary
class FakeClientMetadataFetcher : ClientMetadataFetcher {
    private val documents = ConcurrentHashMap<ClientIdentifier, ClientMetadata>()
    private val fetches = ConcurrentHashMap<ClientIdentifier, Int>()

    fun serve(
        url: ClientIdentifier,
        document: ClientMetadata,
    ) {
        documents[url] = document
    }

    fun fail(url: ClientIdentifier) {
        documents -= url
    }

    fun fetchesOf(url: ClientIdentifier): Int = fetches[url] ?: 0

    override fun fetch(url: ClientIdentifier): ClientMetadata {
        fetches.merge(url, 1, Int::plus)
        return documents[url] ?: throw Refused(IdentityErrors.OAUTH_CLIENT_UNREADABLE)
    }
}
