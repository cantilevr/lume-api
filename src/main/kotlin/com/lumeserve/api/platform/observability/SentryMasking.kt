package com.lumeserve.api.platform.observability

import io.sentry.Breadcrumb
import io.sentry.Hint
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.protocol.Message
import org.springframework.stereotype.Component

@Component
class SentryMasking : SentryOptions.BeforeSendCallback {
    override fun execute(
        event: SentryEvent,
        hint: Hint,
    ): SentryEvent {
        event.message?.let(::mask)
        event.exceptions?.forEach { exception -> exception.value = exception.value?.let(::masked) }
        event.breadcrumbs = event.breadcrumbs?.filter { it.type != HTTP }
        event.breadcrumbs?.forEach(::mask)
        event.request = null
        event.transaction = null
        event.user = null
        return event
    }

    private fun mask(message: Message) {
        message.message = message.message?.let(::masked)
        message.formatted = message.formatted?.let(::masked)
        message.params = message.params?.map(::masked)
    }

    private fun mask(breadcrumb: Breadcrumb) {
        breadcrumb.message = breadcrumb.message?.let(::masked)
        breadcrumb.data.replaceAll { _, value -> if (value is String) masked(value) else value }
    }

    private fun masked(text: String): String = PersonalDataMask.mask(text)

    private companion object {
        const val HTTP = "http"
    }
}
