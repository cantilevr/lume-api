package com.lumeserve.api.platform.observability

import org.slf4j.spi.LoggingEventBuilder

fun LoggingEventBuilder.withField(
    key: String,
    value: Any?,
): LoggingEventBuilder = if (value == null) this else addKeyValue(key, value)
