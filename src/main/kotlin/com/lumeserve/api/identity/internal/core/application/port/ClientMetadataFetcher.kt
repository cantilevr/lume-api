package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier

interface ClientMetadataFetcher {
    /** The client's metadata document at its URL, or `identity.oauth_client.unreadable`. */
    fun fetch(url: ClientIdentifier): ClientMetadata
}
