package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problems
import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID

@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER + 1)
class CallFilter(
    private val clock: Clock,
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(CallFilter::class.java)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val now = clock.instant()
        val actor = actor()
        val key = request.getHeader(IDEMPOTENCY_KEY)
        val sentAt = request.getHeader(OCCURRED_AT)
        val commandId = key?.let(::commandIdOf)
        val occurredAt = sentAt?.let { occurredAtOf(it, now) }
        when {
            actor == null -> {
                answer(
                    request,
                    response,
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    PlatformErrors.SERVER_ERROR,
                )
            }

            key != null && commandId == null -> {
                answer(
                    request,
                    response,
                    HttpStatus.BAD_REQUEST,
                    PlatformErrors.IDEMPOTENCY_KEY_INVALID,
                )
            }

            sentAt != null && occurredAt == null -> {
                answer(
                    request,
                    response,
                    HttpStatus.BAD_REQUEST,
                    PlatformErrors.OCCURRED_AT_INVALID,
                )
            }

            else -> {
                LogContext.put(LogField.ACTOR, actor)
                CurrentCall(actor, commandId, occurredAt ?: now).around {
                    chain.doFilter(request, response)
                }
            }
        }
    }

    private fun actor(): Actor? =
        when (val authentication = SecurityContextHolder.getContext().authentication) {
            null, is AnonymousAuthenticationToken -> {
                AnonymousActor
            }

            is ActorAuthentication -> {
                authentication.actor
            }

            else -> {
                log.error(
                    "Credentials became {}, not an ActorAuthentication",
                    authentication.javaClass.name,
                )
                null
            }
        }

    private fun commandIdOf(key: String): CommandId? =
        key.takeIf { UUID_FORM.matches(it) }?.let { CommandId(UUID.fromString(it)) }

    private fun occurredAtOf(
        sent: String,
        now: Instant,
    ): Instant? {
        val instant =
            try {
                Instant.parse(sent)
            } catch (_: DateTimeParseException) {
                return null
            }
        return instant.takeIf { !it.isAfter(now) && !it.isBefore(now - OLDEST) }
    }

    private fun answer(
        request: HttpServletRequest,
        response: HttpServletResponse,
        status: HttpStatus,
        code: String,
    ) {
        val problem = Problems.of(status, ErrorCode(code))
        val body = checkNotNull(problem.body)
        body.instance = URI.create(request.requestURI)
        Problems.stamp(request, body)
        response.status = problem.statusCode.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.outputStream.write(json.writeValueAsBytes(body))
    }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val OCCURRED_AT = "Lume-Occurred-At"
        val OLDEST: Duration = Duration.ofDays(7)
        val UUID_FORM =
            Regex("""\p{XDigit}{8}-\p{XDigit}{4}-\p{XDigit}{4}-\p{XDigit}{4}-\p{XDigit}{12}""")
    }
}
