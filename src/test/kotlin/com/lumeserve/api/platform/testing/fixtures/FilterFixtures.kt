package com.lumeserve.api.platform.testing.fixtures

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.boot.test.context.TestComponent
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.web.filter.OncePerRequestFilter
import java.util.concurrent.ConcurrentHashMap

@TestComponent
@Order(ThrowingFilter.ORDER)
class ThrowingFilter : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest) = request.requestURI != PATH

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ): Unit = error("A filter failed for ${LeakingController.EMAIL}")

    companion object {
        const val PATH = "/fixture/filter-boom"
        const val ORDER = -50
    }
}

@TestComponent
@Order(Ordered.HIGHEST_PRECEDENCE)
class MdcProbe : OncePerRequestFilter() {
    val leftAfter = ConcurrentHashMap<String, Map<String, String>>()

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        chain.doFilter(request, response)
        leftAfter[request.requestURI] = MDC.getCopyOfContextMap().orEmpty()
    }
}
