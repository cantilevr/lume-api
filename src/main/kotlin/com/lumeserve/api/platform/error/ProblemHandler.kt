package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.error.PlatformErrors.METHOD_NOT_ALLOWED
import com.lumeserve.api.platform.error.PlatformErrors.REQUEST_FIELD_MALFORMED
import com.lumeserve.api.platform.error.PlatformErrors.REQUEST_MALFORMED
import com.lumeserve.api.platform.error.PlatformErrors.ROUTE_UNKNOWN
import com.lumeserve.api.platform.error.PlatformErrors.SERVER_ERROR
import com.lumeserve.api.platform.error.PlatformErrors.UNSUPPORTED_TYPE
import com.lumeserve.api.platform.observability.CallAttributes
import com.lumeserve.api.shared.InvalidValue
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingPathVariableException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
class ProblemHandler {
    @ExceptionHandler(Refusal::class)
    fun refusal(refusal: Refusal): Problem = Problems.of(refusal)

    @ExceptionHandler(InvalidValue::class)
    fun invalidValue(value: InvalidValue): Problem = Problems.of(value)

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable(failure: HttpMessageNotReadableException): Problem =
        Problems.unreadable(failure.cause)

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun mismatchedArgument(failure: MethodArgumentTypeMismatchException): Problem =
        Problems.malformed(failure.name)

    @ExceptionHandler(MissingPathVariableException::class)
    fun blankPathValue(failure: MissingPathVariableException): Problem =
        Problems.malformed(failure.variableName)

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
        Problems.malformed(failure.parameterName)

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
}
