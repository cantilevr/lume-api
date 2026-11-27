package com.lumeserve.api.platform.error

import com.lumeserve.api.shared.ErrorCode
import com.lumeserve.api.shared.FieldError
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import java.time.Duration

typealias Problem = ResponseEntity<ProblemDetail>

object Problems {
    private const val MILLIS = 1000L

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

    private fun entryOf(error: FieldError): Map<String, Any?> =
        mapOf("field" to error.field, "code" to error.code.key, "params" to error.params)

    private fun secondsOf(duration: Duration): String =
        ((duration.toMillis() + MILLIS - 1) / MILLIS).toString()
}
