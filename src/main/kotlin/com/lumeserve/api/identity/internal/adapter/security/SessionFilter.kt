package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.application.service.SessionReader
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.platform.security.ActorAuthentication
import com.lumeserve.api.platform.security.PersonActor
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import java.time.Clock

class SessionFilter(
    private val reader: SessionReader,
    private val store: SessionStore,
    private val cookie: SessionCookie,
    private val clock: Clock,
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val fromCookie = cookie.valueOf(request)
        val sent = fromCookie ?: bearerOf(request)
        if (sent == null) {
            chain.doFilter(request, response)
            return
        }
        val token = Token.parse(sent)
        val session = token?.let { reader.active(it.hash()) }
        if (token == null || session == null) {
            if (fromCookie != null) response.addHeader(HttpHeaders.SET_COOKIE, cookie.cleared())
            ApiKeyFilter.refuse(request, response, json)
            return
        }
        if (session.isTouchDue(clock.instant()) && store.touch(session.id) && fromCookie != null) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.opened(token))
        }
        val context = SecurityContextHolder.getContextHolderStrategy()
        context.context =
            context.createEmptyContext().apply {
                authentication = ActorAuthentication(PersonActor(session.person, session.id))
            }
        chain.doFilter(request, response)
    }

    companion object {
        private const val BEARER = "Bearer "

        fun bearerOf(request: HttpServletRequest): String? =
            request
                .getHeader(HttpHeaders.AUTHORIZATION)
                ?.takeIf { it.startsWith(BEARER, ignoreCase = true) }
                ?.substring(BEARER.length)
    }
}
