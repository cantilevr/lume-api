package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problems
import com.lumeserve.api.platform.security.ActorAuthentication
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AdminCalls
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper

class ApiKeyFilter(
    private val hash: ApiKeyHash,
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val key = request.getHeader(HEADER)
        if (key == null || !hash.matches(key)) {
            refuse(request, response, json)
            return
        }
        val context = SecurityContextHolder.getContextHolderStrategy()
        context.context =
            context.createEmptyContext().apply { authentication = ActorAuthentication(AdminActor) }
        chain.doFilter(request, response)
    }

    companion object {
        const val HEADER = AdminCalls.KEY_HEADER

        fun refuse(
            request: HttpServletRequest,
            response: HttpServletResponse,
            json: JsonMapper,
        ) = Problems.answer(
            request,
            response,
            HttpStatus.UNAUTHORIZED,
            PlatformErrors.AUTH_REQUIRED,
            json,
        )
    }
}

class StrayApiKeyFilter(
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        if (request.getHeader(ApiKeyFilter.HEADER) != null) {
            ApiKeyFilter.refuse(request, response, json)
            return
        }
        chain.doFilter(request, response)
    }
}
