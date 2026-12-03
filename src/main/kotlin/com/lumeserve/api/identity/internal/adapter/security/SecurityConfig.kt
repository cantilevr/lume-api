package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.application.service.SessionReader
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.platform.observability.TraceIdFilter
import com.lumeserve.api.platform.security.AdminCalls
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter
import org.springframework.security.web.header.HeaderWriter
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration

@Configuration
@EnableConfigurationProperties(ApiKeyHash::class, SessionCookie::class, AllowedOrigin::class)
class SecurityConfig(
    private val json: JsonMapper,
    private val origin: AllowedOrigin,
) {
    @Bean
    @Order(ADMIN)
    fun adminChain(
        http: HttpSecurity,
        hash: ApiKeyHash,
    ): SecurityFilterChain =
        stateless(http.securityMatcher(AdminCalls.PATHS))
            .addFilterBefore(ApiKeyFilter(hash, json), AuthorizationFilter::class.java)
            .build()

    @Bean
    @Order(EVERYTHING_ELSE)
    fun everythingElseChain(
        http: HttpSecurity,
        reader: SessionReader,
        store: SessionStore,
        cookie: SessionCookie,
        clock: Clock,
    ): SecurityFilterChain =
        stateless(http)
            .cors { it.configurationSource(cors()) }
            .addFilterBefore(StrayApiKeyFilter(json), AuthorizationFilter::class.java)
            .addFilterAfter(
                SessionFilter(reader, store, cookie, clock, json),
                StrayApiKeyFilter::class.java,
            ).build()

    private fun stateless(http: HttpSecurity): HttpSecurity =
        http
            .csrf { it.disable() }
            .headers(::securityHeaders)
            .anonymous { it.disable() }
            .requestCache { it.disable() }
            .logout { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { it.anyRequest().permitAll() }

    private fun securityHeaders(headers: HeadersConfigurer<HttpSecurity>) {
        headers
            .defaultsDisabled()
            .contentTypeOptions {}
            .frameOptions { it.deny() }
            .referrerPolicy { it.policy(ReferrerPolicy.NO_REFERRER) }
            .contentSecurityPolicy { it.policyDirectives(CONTENT_SECURITY_POLICY) }
            .addHeaderWriter(
                HeaderWriter {
                    _,
                    response,
                    ->
                    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store")
                },
            )
    }

    private fun cors(): CorsConfigurationSource {
        val config =
            CorsConfiguration().apply {
                allowedOrigins = listOf(origin.value)
                allowCredentials = true
                allowedMethods = METHODS.map { it.name() }
                allowedHeaders = listOf(HttpHeaders.CONTENT_TYPE, IDEMPOTENCY_KEY)
                exposedHeaders = listOf(TraceIdFilter.HEADER, HttpHeaders.RETRY_AFTER)
                maxAge = PREFLIGHT_CACHED.seconds
            }
        return UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/**", config) }
    }

    private companion object {
        const val ADMIN = 1
        const val EVERYTHING_ELSE = 2
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val CONTENT_SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'"
        val METHODS =
            listOf(
                HttpMethod.GET,
                HttpMethod.POST,
                HttpMethod.PUT,
                HttpMethod.PATCH,
                HttpMethod.DELETE,
            )
        val PREFLIGHT_CACHED: Duration = Duration.ofMinutes(10)
    }
}
