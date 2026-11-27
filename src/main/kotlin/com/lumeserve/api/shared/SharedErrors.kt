package com.lumeserve.api.shared

object SharedErrors {
    const val REQUEST_MALFORMED = "request.malformed"
    const val REQUEST_FIELD_MALFORMED = "request.field.malformed"
    const val REQUEST_FIELD_UNKNOWN = "request.field.unknown"
    const val IDEMPOTENCY_KEY_MISSING = "request.idempotency_key.missing"
    const val IDEMPOTENCY_KEY_INVALID = "request.idempotency_key.invalid"
    const val AUTH_REQUIRED = "auth.required"
    const val ACCESS_DENIED = "access.denied"
    const val PRODUCT_OFF = "product.off"
    const val ROUTE_UNKNOWN = "request.route_unknown"
    const val METHOD_NOT_ALLOWED = "request.method_not_allowed"
    const val CONFLICT_STALE = "conflict.stale"
    const val COMMAND_IN_PROGRESS = "command.in_progress"
    const val COMMAND_ALREADY_DONE = "command.already_done"
    const val UNSUPPORTED_TYPE = "request.unsupported_type"
    const val REQUEST_INVALID = "request.invalid"
    const val COMMAND_ID_REUSED = "command.id_reused"
    const val SERVER_ERROR = "server.error"
    const val SERVER_UNAVAILABLE = "server.unavailable"
    const val EMAIL_REQUIRED = "email.required"
    const val EMAIL_TOO_LONG = "email.too_long"
    const val EMAIL_INVALID = "email.invalid"
    const val LANGUAGE_REQUIRED = "language.required"
    const val LANGUAGE_INVALID = "language.invalid"

    val machinery: List<String> =
        listOf(
            REQUEST_MALFORMED,
            REQUEST_FIELD_MALFORMED,
            REQUEST_FIELD_UNKNOWN,
            IDEMPOTENCY_KEY_MISSING,
            IDEMPOTENCY_KEY_INVALID,
            AUTH_REQUIRED,
            ACCESS_DENIED,
            PRODUCT_OFF,
            ROUTE_UNKNOWN,
            METHOD_NOT_ALLOWED,
            CONFLICT_STALE,
            COMMAND_IN_PROGRESS,
            COMMAND_ALREADY_DONE,
            UNSUPPORTED_TYPE,
            REQUEST_INVALID,
            COMMAND_ID_REUSED,
            SERVER_ERROR,
            SERVER_UNAVAILABLE,
        )
}
