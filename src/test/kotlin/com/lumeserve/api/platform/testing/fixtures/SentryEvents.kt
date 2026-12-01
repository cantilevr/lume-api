package com.lumeserve.api.platform.testing.fixtures

import io.sentry.Hint
import io.sentry.ISerializer
import io.sentry.ITransportFactory
import io.sentry.RequestDetails
import io.sentry.SentryEnvelope
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.transport.ITransport
import io.sentry.transport.RateLimiter
import org.springframework.boot.test.context.TestComponent
import java.io.StringWriter
import java.util.concurrent.CopyOnWriteArrayList

@TestComponent
class SentryEvents : ITransportFactory {
    private val sent = CopyOnWriteArrayList<Pair<SentryEvent, String>>()

    fun containing(marker: String): List<Pair<SentryEvent, String>> =
        sent.filter { (_, json) -> marker in json }

    override fun create(
        options: SentryOptions,
        requestDetails: RequestDetails,
    ): ITransport = Captured(options.serializer)

    private inner class Captured(
        private val serializer: ISerializer,
    ) : ITransport {
        override fun send(
            envelope: SentryEnvelope,
            hint: Hint,
        ) {
            envelope.items.mapNotNull { it.getEvent(serializer) }.forEach {
                val json = StringWriter().also { out -> serializer.serialize(it, out) }.toString()
                sent += it to json
            }
        }

        override fun flush(timeoutMillis: Long) = Unit

        override fun getRateLimiter(): RateLimiter? = null

        override fun close(isRestarting: Boolean) = Unit

        override fun close() = Unit
    }
}
