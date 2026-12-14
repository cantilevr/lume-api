package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Command
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.event.AccountEvent
import com.lumeserve.api.platform.event.EventHeader
import com.lumeserve.api.platform.event.EventPublisher
import com.lumeserve.api.platform.event.Listener
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.EventRows
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.micrometer.tracing.TraceContext
import io.micrometer.tracing.Tracer
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@TestConfiguration(proxyBeanMethods = false)
@Import(
    WidgetPublisher::class,
    PublishWidgetUseCase::class,
    HearWidgetUseCase::class,
    HearWidgetInCellarUseCase::class,
    WidgetListener::class,
    Hearings::class,
    EventRows::class,
    EventBench::class,
)
class TestEvents

object EventPermissions {
    val WIDGETS_PUBLISH = Permission(Module.ACCOUNT, "widgets", "publish")
    val WIDGETS_HEAR = Permission(Module.ACCOUNT, "widgets", "hear")
    val WIDGETS_HEAR_IN_CELLAR = Permission(Module.CELLAR, "widgets", "hear")
}

data class WidgetAdded(
    override val header: EventHeader,
    val name: String,
) : AccountEvent(header)

data class PublishWidgetCommand(
    override val account: AccountId,
    val name: String,
    val rollsBack: Boolean = false,
) : Command<EventHeader>,
    ForAccount

data class HearWidgetCommand(
    override val account: AccountId,
    val name: String,
) : Command<Unit>,
    ForAccount

data class HearWidgetInCellarCommand(
    override val account: AccountId,
    val name: String,
) : Command<Unit>,
    ForAccount

@TestComponent
class WidgetPublisher(
    private val db: DSLContext,
    private val events: EventPublisher,
) {
    @Transactional
    fun add(
        @InAccount account: AccountId,
        name: String,
        rollsBack: Boolean,
    ): EventHeader {
        db
            .insertInto(WIDGET)
            .set(WIDGET.ACCOUNT_ID, account.value)
            .set(WIDGET.ID, UUID.randomUUID())
            .set(WIDGET.NAME, name)
            .execute()
        val event = WidgetAdded(events.header(), name)
        events.publish(event)
        check(!rollsBack) { "the widget rolls back" }
        return event.header
    }

    fun publishOutside(header: EventHeader) = events.publish(WidgetAdded(header, "outside"))
}

@TestComponent
class PublishWidgetUseCase(
    private val publisher: WidgetPublisher,
) : CommandUseCase<PublishWidgetCommand, EventHeader> {
    override val permission = EventPermissions.WIDGETS_PUBLISH

    override fun execute(input: PublishWidgetCommand): EventHeader =
        publisher.add(input.account, input.name, input.rollsBack)
}

@TestComponent
class HearWidgetUseCase(
    private val hearings: Hearings,
    private val tracer: Tracer,
    private val recorder: Recorder,
) : CommandUseCase<HearWidgetCommand, Unit> {
    override val permission = EventPermissions.WIDGETS_HEAR

    override fun execute(input: HearWidgetCommand) {
        hearings.ran(input.name)
        hearings.heard[input.name] =
            Hearing(
                CurrentCall.get(),
                tracer.currentSpan()?.context(),
                recorder.widgets(input.account, input.name),
            )
        hearings.refusing[input.name]?.let { throw Refused(it) }
    }
}

@TestComponent
class HearWidgetInCellarUseCase(
    private val hearings: Hearings,
) : CommandUseCase<HearWidgetInCellarCommand, Unit> {
    override val permission = EventPermissions.WIDGETS_HEAR_IN_CELLAR

    override fun execute(input: HearWidgetInCellarCommand) {
        hearings.ran(input.name)
    }
}

@TestComponent
class WidgetListener(
    private val dispatcher: Dispatcher,
    private val hearings: Hearings,
) {
    @Listener(NAME)
    fun on(event: WidgetAdded) {
        hearings.delivered(event.name)
        if (hearings.fails(event.name)) error("the listener fails")
        val account = checkNotNull(event.header.accountId)
        if (event.name in hearings.inCellar) {
            dispatcher.send(HearWidgetInCellarCommand(account, event.name))
        } else {
            dispatcher.send(HearWidgetCommand(account, event.name))
        }
    }

    companion object {
        const val NAME = "test:hear-widget"
    }
}

@TestComponent
class Hearings {
    val heard = ConcurrentHashMap<String, Hearing>()
    private val failing = ConcurrentHashMap<String, AtomicInteger>()
    val refusing = ConcurrentHashMap<String, String>()
    val inCellar: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val runs = ConcurrentHashMap<String, AtomicInteger>()
    private val deliveries = ConcurrentHashMap<String, AtomicInteger>()

    fun failNext(
        name: String,
        times: Int = 1,
    ) {
        failing[name] = AtomicInteger(times)
    }

    fun fails(name: String): Boolean = (failing[name]?.getAndDecrement() ?: 0) > 0

    fun ran(name: String) = runs.computeIfAbsent(name) { AtomicInteger() }.incrementAndGet()

    fun runsOf(name: String): Int = runs[name]?.get() ?: 0

    fun delivered(name: String) =
        deliveries.computeIfAbsent(name) { AtomicInteger() }.incrementAndGet()

    fun deliveriesOf(name: String): Int = deliveries[name]?.get() ?: 0
}

data class Hearing(
    val call: CurrentCall,
    val span: TraceContext?,
    val widgetsSeen: Int,
)
