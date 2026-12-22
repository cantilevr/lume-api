package com.lumeserve.api.platform.error

import java.time.Duration

sealed class Refusal(
    val code: ErrorCode,
    val params: Map<String, Any?>,
) : RuntimeException(code.key)

class Refused(
    code: String,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params)

class Invalid(
    val errors: List<FieldError>,
) : Refusal(ErrorCode(PlatformErrors.REQUEST_INVALID), emptyMap())

class Malformed(
    code: String,
    params: Map<String, Any?> = emptyMap(),
    val errors: List<FieldError> = emptyList(),
) : Refusal(ErrorCode(code), params)

class Unauthenticated(
    code: String,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params)

class NotFound(
    code: String,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params)

class NotAllowed(
    code: String,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params)

class Conflict(
    code: String,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params)

class Unavailable(
    code: String,
    cause: Throwable? = null,
) : Refusal(ErrorCode(code), emptyMap()) {
    init {
        cause?.let(::initCause)
    }
}

class TryLater(
    code: String,
    val retryAfter: Duration,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params) {
    companion object {
        fun wholeSeconds(duration: Duration): Long =
            duration.seconds + if (duration.nano > 0) 1 else 0
    }
}
