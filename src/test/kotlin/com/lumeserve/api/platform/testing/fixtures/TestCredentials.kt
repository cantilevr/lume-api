package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.security.ActorAuthentication
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.shared.PersonId
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

@TestConfiguration(proxyBeanMethods = false)
class TestCredentials {
    @Bean
    fun testCredentialsChain(http: HttpSecurity): SecurityFilterChain =
        http
            .csrf { it.disable() }
            .anonymous { it.disable() }
            .addFilterBefore(ActorHeaderFilter(), AnonymousAuthenticationFilter::class.java)
            .authorizeHttpRequests { it.anyRequest().permitAll() }
            .build()

    private class ActorHeaderFilter : OncePerRequestFilter() {
        override fun doFilterInternal(
            request: HttpServletRequest,
            response: HttpServletResponse,
            chain: FilterChain,
        ) {
            actorOf(request.getHeader(HEADER))?.let {
                SecurityContextHolder.getContext().authentication = ActorAuthentication(it)
            }
            chain.doFilter(request, response)
        }

        private fun actorOf(header: String?) =
            when {
                header == null -> {
                    null
                }

                header == "admin" -> {
                    AdminActor
                }

                else -> {
                    header.split(" ").let { (person, session) ->
                        PersonActor(
                            PersonId(UUID.fromString(person)),
                            SessionId(UUID.fromString(session)),
                        )
                    }
                }
            }
    }

    companion object {
        const val HEADER = "X-Test-Actor"
    }
}
