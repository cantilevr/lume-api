package com.lumeserve.api.platform.limits

import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problems
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.observability.CallAttributes
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SystemActor
import io.micrometer.core.instrument.MeterRegistry
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import java.time.Duration

@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER + 2)
class LimitFilter(
    private val limits: RateLimits,
    private val meters: MeterRegistry,
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val counted = countedAs(request)
        val wait = counted?.let { limits.take(it.rule, it.key) }
        if (counted == null || wait == null) {
            chain.doFilter(request, response)
        } else {
            meters.counter(REFUSED, "rule", counted.rule.tag).increment()
            refuse(request, response, wait)
        }
    }

    private fun countedAs(request: HttpServletRequest): LimitKey? =
        when (val actor = CurrentCall.get().actor) {
            is PersonActor -> LimitKey(LimitRule.PEOPLE, actor.person.toString())
            is AgentActor -> LimitKey(LimitRule.AGENTS, actor.account.toString())
            AnonymousActor -> anonymousKey(request)
            AdminActor, SystemActor -> null
        }

    private fun anonymousKey(request: HttpServletRequest): LimitKey? {
        if (request.requestURI in UNCOUNTED_BY_ADDRESS) return null
        return ClientAddress.of(request)?.let { LimitKey(LimitRule.ANONYMOUS, it) }
    }

    private fun refuse(
        request: HttpServletRequest,
        response: HttpServletResponse,
        wait: Duration,
    ) {
        if (request.requestURI.startsWith(OAUTH)) {
            refuseAsOAuth(request, response, wait)
        } else {
            val problem =
                Problems.of(
                    HttpStatus.TOO_MANY_REQUESTS,
                    ErrorCode(PlatformErrors.REQUEST_TOO_MANY),
                    mapOf("retryAfter" to TryLater.wholeSeconds(wait)),
                    wait,
                )
            Problems.answer(request, response, problem, json)
        }
    }

    private fun refuseAsOAuth(
        request: HttpServletRequest,
        response: HttpServletResponse,
        wait: Duration,
    ) {
        request.setAttribute(CallAttributes.REFUSAL_CODE, PlatformErrors.REQUEST_TOO_MANY)
        response.status = HttpStatus.TOO_MANY_REQUESTS.value()
        response.setHeader(HttpHeaders.RETRY_AFTER, TryLater.wholeSeconds(wait).toString())
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.outputStream.write(json.writeValueAsBytes(OAUTH_TOO_MANY))
    }

    private companion object {
        const val REFUSED = "lume.limit.refused"
        const val OAUTH = "/oauth/"
        val UNCOUNTED_BY_ADDRESS = setOf("/oauth/token", "/oauth/revoke")
        val OAUTH_TOO_MANY = mapOf("error" to "temporarily_unavailable")
    }
}
