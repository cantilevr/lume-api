package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problems
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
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
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val now = clock.instant()
        val key = request.getHeader(IDEMPOTENCY_KEY)
        val sentAt = request.getHeader(OCCURRED_AT)
        val commandId = key?.let(::commandIdOf)
        val occurredAt = sentAt?.let { occurredAtOf(it, now) }
        when {
            key != null && commandId == null -> {
                refuse(
                    response,
                    PlatformErrors.IDEMPOTENCY_KEY_INVALID,
                )
            }

            sentAt != null && occurredAt == null -> {
                refuse(
                    response,
                    PlatformErrors.OCCURRED_AT_INVALID,
                )
            }

            else -> {
                CurrentCall(actor(), commandId, occurredAt ?: now).around {
                    chain.doFilter(request, response)
                }
            }
        }
    }

    private fun actor(): Actor =
        when (val authentication = SecurityContextHolder.getContext().authentication) {
            null -> {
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
                Instant.parse(sent)
            } catch (_: DateTimeParseException) {
                return null
            }
        return instant.takeIf { !it.isAfter(now) && !it.isBefore(now - OLDEST) }
    }

    private fun refuse(
        response: HttpServletResponse,
        code: String,
    ) {
        val problem = Problems.of(HttpStatus.BAD_REQUEST, ErrorCode(code))
        response.status = problem.statusCode.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        json.writeValue(response.outputStream, problem.body)
    }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val OCCURRED_AT = "Lume-Occurred-At"
        val OLDEST: Duration = Duration.ofDays(7)
        val UUID_FORM =
            Regex("""\p{XDigit}{8}-\p{XDigit}{4}-\p{XDigit}{4}-\p{XDigit}{4}-\p{XDigit}{12}""")
    }
}
