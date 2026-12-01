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
    val retryAfter: Duration? = null,
) : Refusal(ErrorCode(code), params)

class TryLater(
    code: String,
    val retryAfter: Duration,
    params: Map<String, Any?> = emptyMap(),
) : Refusal(ErrorCode(code), params) {
    val isServerSide: Boolean get() = code.key == PlatformErrors.SERVER_UNAVAILABLE
}
