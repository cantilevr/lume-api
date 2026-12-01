package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problems
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.HandlerMapping
import tools.jackson.databind.json.JsonMapper

@Component
@Order(ObservabilityOrder.REQUEST_BOUNDARY)
class RequestBoundary(
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(RequestBoundary::class.java)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val started = System.nanoTime()
        LogContext.with(emptyMap()) {
            val escaped = runChain(request, response, chain)
            val failure = escaped ?: request.getAttribute(CallAttributes.FAILURE) as? Throwable
            failure?.let { log.error("Unexpected failure", it) }
            if (escaped != null) answer(request, response)
            if (!Machinery.isAddress(request.requestURI)) {
                write(request, response, (System.nanoTime() - started) / NANOS_PER_MILLI)
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runChain(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ): Throwable? =
        try {
            chain.doFilter(request, response)
            null
        } catch (failure: Exception) {
            (failure as? ServletException)?.rootCause ?: failure
        }

    private fun answer(
        request: HttpServletRequest,
        response: HttpServletResponse,
    ) {
        if (response.isCommitted) return
        response.resetBuffer()
        Problems.answer(
            request,
            response,
            HttpStatus.INTERNAL_SERVER_ERROR,
            PlatformErrors.SERVER_ERROR,
            json,
        )
    }

    private fun write(
        request: HttpServletRequest,
        response: HttpServletResponse,
        durationMs: Long,
    ) {
        val route =
            request
                .getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)
                ?.toString()
                ?.takeIf { it != ANY_PATH }
        log
            .atInfo()
            .addKeyValue("method", request.method)
            .withField("route", route)
            .addKeyValue("status", response.status)
            .withField("code", request.getAttribute(CallAttributes.REFUSAL_CODE))
            .addKeyValue("duration_ms", durationMs)
            .log("{} {} {}", request.method, route ?: "-", response.status)
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val ANY_PATH = "/**"
    }
}
