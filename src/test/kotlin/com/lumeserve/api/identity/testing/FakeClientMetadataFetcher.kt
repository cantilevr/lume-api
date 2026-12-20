package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.application.port.ClientMetadataFetcher
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Refused
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.ConcurrentHashMap

/** Replaces `HttpClientMetadataFetcher`: serves the documents a test gives, and counts fetches. */
@TestComponent
@Primary
class FakeClientMetadataFetcher : ClientMetadataFetcher {
    private val documents = ConcurrentHashMap<ClientIdentifier, ClientMetadata>()
    private val fetches = ConcurrentHashMap<ClientIdentifier, Int>()

    /** Serves [document] at [url] from now on, in place of anything served or failing there. */
    fun serve(
        url: ClientIdentifier,
        document: ClientMetadata,
    ) {
        documents[url] = document
    }

    /** Makes every fetch of [url] fail from now on, as a site that's down or answers nonsense. */
    fun fail(url: ClientIdentifier) {
        documents -= url
    }

    fun fetchesOf(url: ClientIdentifier): Int = fetches[url] ?: 0

    override fun fetch(url: ClientIdentifier): ClientMetadata {
        fetches.merge(url, 1, Int::plus)
        return documents[url] ?: throw Refused(IdentityErrors.OAUTH_CLIENT_UNREADABLE)
    }
}
