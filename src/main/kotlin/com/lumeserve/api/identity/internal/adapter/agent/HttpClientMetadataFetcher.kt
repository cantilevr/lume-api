package com.lumeserve.api.identity.internal.adapter.agent

import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.application.port.ClientMetadataFetcher
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.observability.OutsideCall
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.observability.OutsideCalls.Outcome
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.time.Duration

class HttpClientMetadataFetcher(
    private val client: RestClient,
    private val json: JsonMapper,
    private val outsideCalls: OutsideCalls,
    private val httpsPort: Int = HTTPS_PORT,
) : ClientMetadataFetcher {
    override fun fetch(url: ClientIdentifier): ClientMetadata {
        val uri = URI(url.value)
        if (!isFetchable(url, uri)) throw unreadable()
        val started = System.nanoTime()
        var status: Int? = null
        val result =
            runCatching {
                client
                    .get()
                    .uri(uri)
                    .accept(MediaType.APPLICATION_JSON)
                    .exchange { _, response ->
                        status = response.statusCode.value()
                        read(response)
                    }
            }
        if (!isRefusedAddress(result.exceptionOrNull())) record(result.isSuccess, status, started)
        return result.getOrElse { throw unreadable() }
    }

    private fun isFetchable(
        url: ClientIdentifier,
        uri: URI,
    ): Boolean = url.isDocument && uri.rawUserInfo == null && portOf(uri) == httpsPort

    private fun portOf(uri: URI): Int = if (uri.port == -1) HTTPS_PORT else uri.port

    private fun isRefusedAddress(failure: Throwable?): Boolean =
        generateSequence(failure) { it.cause }.any { it is CheckedDns.RefusedAddress }

    private fun record(
        done: Boolean,
        status: Int?,
        started: Long,
    ) {
        outsideCalls.record(
            OutsideCall(
                SERVICE,
                OPERATION,
                if (done) Outcome.DONE else Outcome.FAILED,
                status,
                Duration.ofNanos(System.nanoTime() - started),
            ),
        )
    }

    private fun read(response: ClientHttpResponse): ClientMetadata {
        check(response.statusCode.is2xxSuccessful) { "answered ${response.statusCode}" }
        val type = response.headers.contentType
        check(
            type != null && MediaType.APPLICATION_JSON.equalsTypeAndSubtype(type),
        ) { "answered $type" }
        check(response.headers.contentLength <= MAX_BYTES) { "answered over $MAX_BYTES bytes" }
        val body = response.body.readNBytes(MAX_BYTES + 1)
        check(body.size <= MAX_BYTES) { "answered over $MAX_BYTES bytes" }
        return documentOf(json.readTree(body))
    }

    private fun documentOf(root: JsonNode): ClientMetadata {
        check(root.isObject) { "isn't a JSON object" }
        return ClientMetadata(
            clientId = checkNotNull(textOf(root, "client_id")) { "has no client_id" },
            clientName = textOf(root, "client_name"),
            redirectUris = textsOf(root, "redirect_uris"),
            tokenEndpointAuthMethod = textOf(root, "token_endpoint_auth_method"),
        )
    }

    private fun textOf(
        root: JsonNode,
        field: String,
    ): String? {
        val node = root.get(field)?.takeUnless { it.isNull } ?: return null
        check(node.isString) { "$field isn't text" }
        return node.stringValue()
    }

    private fun textsOf(
        root: JsonNode,
        field: String,
    ): List<String> {
        val node = root.get(field)?.takeUnless { it.isNull } ?: return emptyList()
        check(node.isArray && node.values().all { it.isString }) { "$field isn't a list of text" }
        return node.values().map { it.stringValue() }
    }

    private fun unreadable() = Refused(IdentityErrors.OAUTH_CLIENT_UNREADABLE)

    companion object {
        const val SERVICE = "client-metadata"
        const val OPERATION = "fetch"
        const val MAX_BYTES = 5 * 1024
        private const val HTTPS_PORT = 443
    }
}
