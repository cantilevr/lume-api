package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.error.PlatformErrors.METHOD_NOT_ALLOWED
import com.lumeserve.api.platform.error.PlatformErrors.REQUEST_FIELD_MALFORMED
import com.lumeserve.api.platform.error.PlatformErrors.REQUEST_FIELD_UNKNOWN
import com.lumeserve.api.platform.error.PlatformErrors.REQUEST_MALFORMED
import com.lumeserve.api.platform.error.PlatformErrors.ROUTE_UNKNOWN
import com.lumeserve.api.platform.error.PlatformErrors.SERVER_ERROR
import com.lumeserve.api.platform.error.PlatformErrors.UNSUPPORTED_TYPE
import com.lumeserve.api.platform.observability.CallAttributes
import com.lumeserve.api.shared.InvalidValue
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatus.TOO_MANY_REQUESTS
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException
import tools.jackson.databind.DatabindException
import tools.jackson.databind.exc.MismatchedInputException
import tools.jackson.databind.exc.UnrecognizedPropertyException

@RestControllerAdvice
class ProblemHandler {
    @ExceptionHandler(Refusal::class)
    fun refusal(refusal: Refusal): Problem = toProblem(refusal)

    @ExceptionHandler(InvalidValue::class)
    fun invalidValue(value: InvalidValue): Problem = toProblem(Refused(value.code, value.params))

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

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun mismatchedQuery(failure: MethodArgumentNotValidException): Problem =
        Problems.of(
            HttpStatus.BAD_REQUEST,
            ErrorCode(REQUEST_MALFORMED),
            errors =
                failure.fieldErrors.map {
                    FieldError(it.field, ErrorCode(REQUEST_FIELD_MALFORMED))
                },
        )

    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun missingParameter(failure: MissingServletRequestParameterException): Problem =
        malformed(failure.parameterName)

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
    fun unexpected(
        failure: Exception,
        request: HttpServletRequest,
    ): Problem {
        request.setAttribute(CallAttributes.FAILURE, failure)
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

            is Malformed -> {
                Problems.of(HttpStatus.BAD_REQUEST, refusal.code, refusal.params)
            }

            is Unauthenticated -> {
                Problems.of(HttpStatus.UNAUTHORIZED, refusal.code, refusal.params)
            }

            is NotFound -> {
                Problems.of(HttpStatus.NOT_FOUND, refusal.code, refusal.params)
            }

            is NotAllowed -> {
                Problems.of(HttpStatus.FORBIDDEN, refusal.code, refusal.params)
            }

            is Conflict -> {
                Problems.of(HttpStatus.CONFLICT, refusal.code, refusal.params)
            }

            is Unavailable -> {
                Problems.of(HttpStatus.SERVICE_UNAVAILABLE, refusal.code, refusal.params)
            }

            is TryLater -> {
                Problems.of(
                    TOO_MANY_REQUESTS,
                    refusal.code,
                    refusal.params,
                    refusal.retryAfter,
                )
            }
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
