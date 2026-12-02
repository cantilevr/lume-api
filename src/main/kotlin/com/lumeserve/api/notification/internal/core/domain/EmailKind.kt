package com.lumeserve.api.notification.internal.core.domain

enum class EmailKind {
    SIGN_IN,
    INVITE,
    ;

    val key: String = name.lowercase().replace('_', '-')
}
