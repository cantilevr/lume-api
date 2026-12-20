package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.application.service.OAuthTokenReader
import com.lumeserve.api.identity.internal.core.application.service.OAuthTokenStore
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.platform.security.ActorAuthentication
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AgentCalls
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import java.time.Clock

class OAuthTokenFilter(
    private val reader: OAuthTokenReader,
    private val store: OAuthTokenStore,
    private val challenge: BearerChallenge,
    private val clock: Clock,
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    private val mcp = PathPatternRequestMatcher.withDefaults().matcher(AgentCalls.MCP)

    override fun shouldNotFilter(request: HttpServletRequest): Boolean = !mcp.matches(request)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val value =
            OAuthTokenValue
                .parse(SessionFilter.bearerOf(request))
                ?.takeIf { it.kind == OAuthTokenKind.ACCESS }
        if (value == null) {
            refuse(request, response, invalidToken = false)
            return
        }
        val active = reader.active(value)
        if (active == null) {
            refuse(request, response, invalidToken = true)
            return
        }
        if (active.token.isTouchDue(clock.instant())) store.touch(active.token.id)
        val connection = active.connection
        val context = SecurityContextHolder.getContextHolderStrategy()
        context.context =
            context.createEmptyContext().apply {
                authentication =
                    ActorAuthentication(
                        AgentActor(
                            connection.person,
                            connection.account,
                            connection.id,
                            connection.client,
                        ),
                    )
            }
        chain.doFilter(request, response)
    }

    private fun refuse(
        request: HttpServletRequest,
        response: HttpServletResponse,
        invalidToken: Boolean,
    ) {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, challenge.header(invalidToken))
        ApiKeyFilter.refuse(request, response, json)
    }
}
