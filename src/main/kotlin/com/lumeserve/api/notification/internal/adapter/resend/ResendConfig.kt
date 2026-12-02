package com.lumeserve.api.notification.internal.adapter.resend

import com.lumeserve.api.notification.internal.adapter.EmailSettings
import com.lumeserve.api.platform.observability.OutsideCalls
import io.micrometer.observation.ObservationRegistry
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "lume.email", name = ["sender"], havingValue = "resend")
class ResendConfig {
    @Bean
    fun resendEmailSender(
        settings: EmailSettings,
        outsideCalls: OutsideCalls,
        observations: ObservationRegistry,
    ): ResendEmailSender =
        ResendEmailSender(
            client(
                RestClient.builder().observationRegistry(observations),
                RESEND_URL,
                apiKeyOf(settings),
            ),
            settings.from,
            outsideCalls,
        )

    private fun apiKeyOf(settings: EmailSettings): String =
        checkNotNull(settings.resendApiKey) {
            "lume.email.resend-api-key is needed when lume.email.sender is resend"
        }

    companion object {
        private const val RESEND_URL = "https://api.resend.com"
        private val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        private val READ_TIMEOUT: Duration = Duration.ofSeconds(10)

        fun client(
            restClients: RestClient.Builder,
            baseUrl: String,
            apiKey: String,
        ): RestClient =
            restClients
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer $apiKey")
                .requestFactory(requestFactory())
                .build()

        private fun requestFactory(): JdkClientHttpRequestFactory =
            JdkClientHttpRequestFactory(
                HttpClient
                    .newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(CONNECT_TIMEOUT)
                    .build(),
            ).apply { setReadTimeout(READ_TIMEOUT) }
    }
}
