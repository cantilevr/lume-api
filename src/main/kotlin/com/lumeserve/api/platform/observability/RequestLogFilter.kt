package com.lumeserve.api.platform.observability

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.HandlerMapping

@Component
@Order(ObservabilityOrder.REQUEST_LOG)
class RequestLogFilter : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(RequestLogFilter::class.java)

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        Machinery.isAddress(request.requestURI)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val started = System.nanoTime()
        LogContext.with(emptyMap()) {
            try {
                chain.doFilter(request, response)
            } finally {
                write(request, response, (System.nanoTime() - started) / NANOS_PER_MILLI)
            }
        }
    }

    private fun write(
        request: HttpServletRequest,
        response: HttpServletResponse,
        durationMs: Long,
    ) {
        val route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)?.toString()
        val code = request.getAttribute(CallAttributes.REFUSAL_CODE)?.toString()
        log
            .atInfo()
            .addKeyValue("method", request.method)
            .withField("route", route)
            .addKeyValue("status", response.status)
            .withField("code", code)
            .addKeyValue("duration_ms", durationMs)
            .log("{} {} {}", request.method, route ?: "-", response.status)
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
