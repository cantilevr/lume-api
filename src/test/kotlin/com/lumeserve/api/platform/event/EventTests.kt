package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.Spans
import com.lumeserve.api.platform.testing.fixtures.module.EventPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestEvents
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.awaitility.Awaitility.await
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import
import tools.jackson.databind.JsonNode
import java.time.Duration
import java.util.UUID

@TestConfiguration(proxyBeanMethods = false)
@Import(TestGates::class, TestEvents::class, CommandRows::class, Spans::class)
class EventTests

fun TestGates.anAccountWithListeners(person: PersonActor): AccountId {
    val account = AccountId(UUID.randomUUID())
    grant(person, account, EventPermissions.WIDGETS_PUBLISH)
    grant(SystemActor, account, EventPermissions.WIDGETS_HEAR)
    return account
}

fun aPerson() = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

fun aWidgetName() = "widget-${UUID.randomUUID()}"

fun EventBench.statusOf(header: EventHeader): String? = rows.of(header.eventId).single().status

fun EventBench.rowOf(header: EventHeader): UUID = rows.of(header.eventId).single().id

fun JsonNode.isFor(header: EventHeader): Boolean = text("caused_by") == header.commandId.toString()

fun eventually(assertion: () -> Unit) {
    await().atMost(Duration.ofSeconds(WAIT_SECONDS)).untilAsserted(assertion)
}

private const val WAIT_SECONDS = 10L
