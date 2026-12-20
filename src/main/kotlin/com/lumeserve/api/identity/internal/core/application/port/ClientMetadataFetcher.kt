package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier

interface ClientMetadataFetcher {
    fun fetch(url: ClientIdentifier): ClientMetadata
}
