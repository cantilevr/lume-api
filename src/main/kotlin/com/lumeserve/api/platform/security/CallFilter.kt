package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problems
import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.UUID

@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER + 1)
class CallFilter(
    private val clock: Clock,
    private val json: JsonMapper,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val now = clock.instant()
        val actor = actor()
        LogContext.put(LogField.ACTOR, actor)
        val key = request.getHeader(IDEMPOTENCY_KEY)
        val sentAt = request.getHeader(OCCURRED_AT)
        val commandId = key?.let(::commandIdOf)
        val occurredAt = sentAt?.let { occurredAtOf(it, now) }
        when {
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
                CurrentCall(actor, commandId, occurredAt ?: now).around {
                    chain.doFilter(request, response)
                }
            }
        }
    }

    private fun actor(): Actor =
        when (val authentication = SecurityContextHolder.getContext().authentication) {
            null, is AnonymousAuthenticationToken -> {
                AnonymousActor
            }

            is ActorAuthentication -> {
                authentication.actor
            }

            else -> {
                error(
                    "Credentials became ${authentication.javaClass.name}, not an ActorAuthentication",
                )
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
                Instant.parse(sent).truncatedTo(ChronoUnit.MICROS)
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
    ) = Problems.answer(request, response, status, code, json)

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val OCCURRED_AT = "Lume-Occurred-At"
        val OLDEST: Duration = Duration.ofDays(7)
        val UUID_FORM =
            Regex("""\p{XDigit}{8}-\p{XDigit}{4}-\p{XDigit}{4}-\p{XDigit}{4}-\p{XDigit}{12}""")
    }
}
