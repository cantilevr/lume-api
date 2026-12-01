package com.lumeserve.api.platform.observability

import io.micrometer.tracing.Tracer
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
@Order(ObservabilityOrder.TRACE_ID)
class TraceIdFilter(
    private val tracer: Tracer,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        tracer.currentSpan()?.context()?.traceId()?.let {
            response.setHeader(HEADER, it)
            request.setAttribute(CallAttributes.TRACE_ID, it)
        }
        chain.doFilter(request, response)
    }

    companion object {
        const val HEADER = "Lume-Trace-Id"
    }
}

object ObservabilityOrder {
    const val TRACE_ID = Ordered.HIGHEST_PRECEDENCE + 2
    const val REQUEST_BOUNDARY = TRACE_ID + 1
}
