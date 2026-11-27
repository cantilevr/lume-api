package com.lumeserve.api.platform.error

import com.lumeserve.api.shared.Conflict
import com.lumeserve.api.shared.ErrorCode
import com.lumeserve.api.shared.FieldError
import com.lumeserve.api.shared.Invalid
import com.lumeserve.api.shared.NotAllowed
import com.lumeserve.api.shared.NotFound
import com.lumeserve.api.shared.Refusal
import com.lumeserve.api.shared.Refused
import com.lumeserve.api.shared.SharedErrors.METHOD_NOT_ALLOWED
import com.lumeserve.api.shared.SharedErrors.REQUEST_FIELD_MALFORMED
import com.lumeserve.api.shared.SharedErrors.REQUEST_FIELD_UNKNOWN
import com.lumeserve.api.shared.SharedErrors.REQUEST_MALFORMED
import com.lumeserve.api.shared.SharedErrors.ROUTE_UNKNOWN
import com.lumeserve.api.shared.SharedErrors.SERVER_ERROR
import com.lumeserve.api.shared.SharedErrors.SERVER_UNAVAILABLE
import com.lumeserve.api.shared.SharedErrors.UNSUPPORTED_TYPE
import com.lumeserve.api.shared.TryLater
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException
import tools.jackson.databind.DatabindException
import tools.jackson.databind.exc.MismatchedInputException
import tools.jackson.databind.exc.UnrecognizedPropertyException

@RestControllerAdvice
class ProblemHandler {
    private val log = LoggerFactory.getLogger(ProblemHandler::class.java)

    @ExceptionHandler(Refusal::class)
    fun refusal(refusal: Refusal): Problem = toProblem(refusal)

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable(failure: HttpMessageNotReadableException): Problem =
        when (val cause = failure.cause) {
            is UnrecognizedPropertyException -> {
                toProblem(
                    Invalid(listOf(FieldError(pathOf(cause), ErrorCode(REQUEST_FIELD_UNKNOWN)))),
                )
            }

            is MismatchedInputException -> {
                malformed(pathOf(cause))
            }

            else -> {
                Problems.of(HttpStatus.BAD_REQUEST, ErrorCode(REQUEST_MALFORMED))
            }
        }

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun mismatchedArgument(failure: MethodArgumentTypeMismatchException): Problem =
        malformed(failure.name)

    @ExceptionHandler(NoResourceFoundException::class)
    fun unknownRoute(): Problem = Problems.of(HttpStatus.NOT_FOUND, ErrorCode(ROUTE_UNKNOWN))

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun wrongMethod(failure: HttpRequestMethodNotSupportedException): Problem =
        Problems.allowing(
            Problems.of(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode(METHOD_NOT_ALLOWED)),
            failure.supportedHttpMethods.orEmpty(),
        )

    @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
    fun unsupportedType(): Problem =
        Problems.of(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode(UNSUPPORTED_TYPE))

    @ExceptionHandler(Exception::class)
    fun unexpected(failure: Exception): Problem {
        log.error("Unexpected failure", failure)
        return Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode(SERVER_ERROR))
    }

    private fun toProblem(refusal: Refusal): Problem =
        when (refusal) {
            is Refused -> {
                Problems.of(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    refusal.code,
                    refusal.params,
                )
            }

            is Invalid -> {
                Problems.of(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    refusal.code,
                    errors = refusal.errors,
                )
            }

            is NotFound -> {
                Problems.of(HttpStatus.NOT_FOUND, refusal.code, refusal.params)
            }

            is NotAllowed -> {
                Problems.of(HttpStatus.FORBIDDEN, refusal.code, refusal.params)
            }

            is Conflict -> {
                Problems.of(
                    HttpStatus.CONFLICT,
                    refusal.code,
                    refusal.params,
                    refusal.retryAfter,
                )
            }

            is TryLater -> {
                Problems.of(
                    statusOf(refusal),
                    refusal.code,
                    refusal.params,
                    refusal.retryAfter,
                )
            }
        }

    private fun statusOf(refusal: TryLater): HttpStatus =
        if (refusal.code.key == SERVER_UNAVAILABLE) {
            HttpStatus.SERVICE_UNAVAILABLE
        } else {
            HttpStatus.TOO_MANY_REQUESTS
        }

    private fun malformed(field: String): Problem =
        Problems.of(
            HttpStatus.BAD_REQUEST,
            ErrorCode(REQUEST_MALFORMED),
            errors = listOf(FieldError(field, ErrorCode(REQUEST_FIELD_MALFORMED))),
        )

    private fun pathOf(failure: DatabindException): String =
        failure.path
            .joinToString("") { reference ->
                reference.propertyName?.let { ".$it" }
                    ?: "[${reference.index}]"
            }.removePrefix(".")
}
