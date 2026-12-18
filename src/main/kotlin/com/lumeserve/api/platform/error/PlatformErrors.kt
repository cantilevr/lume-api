package com.lumeserve.api.platform.error

object PlatformErrors {
    const val REQUEST_MALFORMED = "request.malformed"
    const val REQUEST_FIELD_MALFORMED = "request.field.malformed"
    const val REQUEST_FIELD_UNKNOWN = "request.field.unknown"
    const val IDEMPOTENCY_KEY_MISSING = "request.idempotency_key.missing"
    const val IDEMPOTENCY_KEY_INVALID = "request.idempotency_key.invalid"
    const val OCCURRED_AT_INVALID = "command.occurred_at.invalid"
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
    const val REQUEST_TOO_MANY = "request.too_many"
    const val SERVER_ERROR = "server.error"
    const val SERVER_UNAVAILABLE = "server.unavailable"
    const val PAGING_LIMIT_INVALID = "paging.limit.invalid"
    const val PAGING_CURSOR_INVALID = "paging.cursor.invalid"

    val all: List<String> =
        listOf(
            REQUEST_MALFORMED,
            REQUEST_FIELD_MALFORMED,
            REQUEST_FIELD_UNKNOWN,
            IDEMPOTENCY_KEY_MISSING,
            IDEMPOTENCY_KEY_INVALID,
            OCCURRED_AT_INVALID,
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
            REQUEST_TOO_MANY,
            SERVER_ERROR,
        )
}
