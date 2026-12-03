package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.application.service.SessionReader
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.platform.security.AdminCalls
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter
import tools.jackson.databind.json.JsonMapper
import java.time.Clock

@Configuration
@EnableConfigurationProperties(ApiKeyHash::class, SessionCookie::class)
class SecurityConfig(
    private val json: JsonMapper,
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
            .addFilterBefore(StrayApiKeyFilter(json), AuthorizationFilter::class.java)
            .addFilterAfter(
                SessionFilter(reader, store, cookie, clock, json),
                StrayApiKeyFilter::class.java,
            ).build()

    private fun stateless(http: HttpSecurity): HttpSecurity =
        http
            .csrf { it.disable() }
            .headers { it.disable() }
            .anonymous { it.disable() }
            .requestCache { it.disable() }
            .logout { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { it.anyRequest().permitAll() }

    private companion object {
        const val ADMIN = 1
        const val EVERYTHING_ELSE = 2
    }
}
