package com.lumeserve.api.identity.internal.adapter.agent

import com.lumeserve.api.platform.observability.OutsideCalls
import io.micrometer.observation.ObservationRegistry
import org.apache.hc.client5.http.DnsResolver
import org.apache.hc.client5.http.classic.HttpClient
import org.apache.hc.client5.http.config.ConnectionConfig
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy
import org.apache.hc.core5.concurrent.Cancellable
import org.apache.hc.core5.http.ClassicHttpRequest
import org.apache.hc.core5.ssl.SSLContexts
import org.apache.hc.core5.util.Timeout
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext

@Configuration(proxyBeanMethods = false)
class ClientMetadataConfig {
    @Bean
    fun httpClientMetadataFetcher(
        json: JsonMapper,
        outsideCalls: OutsideCalls,
        observations: ObservationRegistry,
    ): HttpClientMetadataFetcher =
        HttpClientMetadataFetcher(
            client(
                RestClient.builder().observationRegistry(observations),
                CheckedDns(),
                SSLContexts.createDefault(),
            ),
            json,
            outsideCalls,
        )

    companion object {
        /** The whole fetch, from resolving the host to the body's last byte. */
        val DEADLINE: Duration = Duration.ofSeconds(5)

        /**
         * A client that dials only the addresses [dns] answers, verifies TLS against the URL's
         * host, follows no redirect, retries nothing, keeps no connection and no cookie, and gives
         * up after [DEADLINE].
         */
        fun client(
            restClients: RestClient.Builder,
            dns: DnsResolver,
            tls: SSLContext,
        ): RestClient {
            val timeout = Timeout.of(DEADLINE)
            val connections =
                PoolingHttpClientConnectionManagerBuilder
                    .create()
                    .setDnsResolver(dns)
                    .setTlsSocketStrategy(DefaultClientTlsStrategy(tls))
                    .setDefaultConnectionConfig(
                        ConnectionConfig
                            .custom()
                            .setConnectTimeout(timeout)
                            .setSocketTimeout(timeout)
                            .build(),
                    ).build()
            val http =
                HttpClients
                    .custom()
                    .setConnectionManager(connections)
                    .setConnectionReuseStrategy { _, _, _ -> false }
                    .disableRedirectHandling()
                    .disableAutomaticRetries()
                    .disableCookieManagement()
                    .disableContentCompression()
                    .disableAuthCaching()
                    .build()
            return restClients.requestFactory(DeadlineRequestFactory(http)).build()
        }
    }

    /** Cancels each request at [DEADLINE], which closes its connection wherever it is. */
    private class DeadlineRequestFactory(
        http: HttpClient,
    ) : HttpComponentsClientHttpRequestFactory(http) {
        init {
            setReadTimeout(DEADLINE)
        }

        override fun postProcessHttpRequest(request: ClassicHttpRequest) {
            if (request is Cancellable) {
                CompletableFuture
                    .delayedExecutor(DEADLINE.toMillis(), TimeUnit.MILLISECONDS)
                    .execute { request.cancel() }
            }
        }
    }
}
