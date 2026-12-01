package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.observability.CallAttributes
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import java.time.Duration

typealias Problem = ResponseEntity<ProblemDetail>

object Problems {
    private const val MILLIS = 1000L
    private const val SERVER_ERRORS = 500

    fun of(
        status: HttpStatus,
        code: ErrorCode,
        params: Map<String, Any?> = emptyMap(),
        retryAfter: Duration? = null,
        errors: List<FieldError> = emptyList(),
    ): Problem {
        val body = ProblemDetail.forStatus(status)
        body.setProperty("code", code.key)
        body.setProperty("params", params)
        if (errors.isNotEmpty()) body.setProperty("errors", errors.map(::entryOf))
        return ResponseEntity
            .status(status)
            .headers { headers ->
                retryAfter?.let { headers.set(HttpHeaders.RETRY_AFTER, secondsOf(it)) }
            }.body(body)
    }

    fun allowing(
        problem: Problem,
        methods: Set<HttpMethod>,
    ): Problem =
        ResponseEntity
            .status(problem.statusCode)
            .headers { it.allow = methods }
            .body(problem.body)

    fun stamp(
        request: HttpServletRequest,
        body: ProblemDetail,
    ) {
        body.properties?.get("code")?.let { request.setAttribute(CallAttributes.REFUSAL_CODE, it) }
        if (body.status >= SERVER_ERRORS) {
            request.getAttribute(CallAttributes.TRACE_ID)?.let { body.setProperty("traceId", it) }
        }
    }

    private fun entryOf(error: FieldError): Map<String, Any?> =
        mapOf("field" to error.field, "code" to error.code.key, "params" to error.params)

    private fun secondsOf(duration: Duration): String =
        ((duration.toMillis() + MILLIS - 1) / MILLIS).toString()
}
