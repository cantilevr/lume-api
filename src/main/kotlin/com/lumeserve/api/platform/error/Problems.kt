package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.observability.CallAttributes
import com.lumeserve.api.shared.InvalidValue
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import tools.jackson.databind.DatabindException
import tools.jackson.databind.exc.MismatchedInputException
import tools.jackson.databind.exc.UnrecognizedPropertyException
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.time.Duration

typealias Problem = ResponseEntity<ProblemDetail>

object Problems {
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
                retryAfter?.let {
                    headers.set(
                        HttpHeaders.RETRY_AFTER,
                        TryLater.wholeSeconds(it).toString(),
                    )
                }
            }.body(body)
    }

    fun of(refusal: Refusal): Problem =
        when (refusal) {
            is Refused -> {
                of(HttpStatus.UNPROCESSABLE_CONTENT, refusal.code, refusal.params)
            }

            is Invalid -> {
                of(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    refusal.code,
                    errors = refusal.errors,
                )
            }

            is Malformed -> {
                of(HttpStatus.BAD_REQUEST, refusal.code, refusal.params, errors = refusal.errors)
            }

            is Unauthenticated -> {
                of(HttpStatus.UNAUTHORIZED, refusal.code, refusal.params)
            }

            is NotFound -> {
                of(HttpStatus.NOT_FOUND, refusal.code, refusal.params)
            }

            is NotAllowed -> {
                of(HttpStatus.FORBIDDEN, refusal.code, refusal.params)
            }

            is Conflict -> {
                of(HttpStatus.CONFLICT, refusal.code, refusal.params)
            }

            is Unavailable -> {
                of(HttpStatus.SERVICE_UNAVAILABLE, refusal.code, refusal.params)
            }

            is TryLater -> {
                of(
                    HttpStatus.TOO_MANY_REQUESTS,
                    refusal.code,
                    refusal.params,
                    refusal.retryAfter,
                )
            }
        }

    fun of(value: InvalidValue): Problem = of(Refused(value.code, value.params))

    fun unreadable(cause: Throwable?): Problem =
        when (cause) {
            is UnrecognizedPropertyException -> {
                of(
                    Invalid(
                        listOf(
                            FieldError(
                                pathOf(cause),
                                ErrorCode(PlatformErrors.REQUEST_FIELD_UNKNOWN),
                            ),
                        ),
                    ),
                )
            }

            is MismatchedInputException -> {
                malformed(pathOf(cause))
            }

            else -> {
                of(HttpStatus.BAD_REQUEST, ErrorCode(PlatformErrors.REQUEST_MALFORMED))
            }
        }

    fun malformed(field: String): Problem =
        of(
            HttpStatus.BAD_REQUEST,
            ErrorCode(PlatformErrors.REQUEST_MALFORMED),
            errors = listOf(FieldError(field, ErrorCode(PlatformErrors.REQUEST_FIELD_MALFORMED))),
        )

    fun allowing(
        problem: Problem,
        methods: Set<HttpMethod>,
    ): Problem =
        ResponseEntity
            .status(problem.statusCode)
            .headers { it.allow = methods }
            .body(problem.body)

    fun answer(
        request: HttpServletRequest,
        response: HttpServletResponse,
        status: HttpStatus,
        code: String,
        json: JsonMapper,
    ) = answer(request, response, of(status, ErrorCode(code)), json)

    fun answer(
        request: HttpServletRequest,
        response: HttpServletResponse,
        problem: Problem,
        json: JsonMapper,
    ) {
        val body = checkNotNull(problem.body)
        body.instance = URI.create(request.requestURI)
        stamp(request, body)
        response.status = problem.statusCode.value()
        problem.headers.forEach { name, values -> values.forEach { response.addHeader(name, it) } }
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.outputStream.write(json.writeValueAsBytes(body))
    }

    fun stamp(
        request: HttpServletRequest,
        body: ProblemDetail,
    ) {
        body.properties?.get("code")?.let { request.setAttribute(CallAttributes.REFUSAL_CODE, it) }
        if (body.status >= SERVER_ERRORS) {
            request.getAttribute(CallAttributes.TRACE_ID)?.let { body.setProperty("traceId", it) }
        }
    }

    private fun pathOf(failure: DatabindException): String =
        failure.path
            .joinToString("") { reference ->
                reference.propertyName?.let { ".$it" }
                    ?: "[${reference.index}]"
            }.removePrefix(".")

    private fun entryOf(error: FieldError): Map<String, Any?> =
        mapOf("field" to error.field, "code" to error.code.key, "params" to error.params)
}
