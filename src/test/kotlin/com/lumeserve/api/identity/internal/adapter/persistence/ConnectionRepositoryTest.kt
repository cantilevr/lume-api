package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.CONNECTION
import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, IdentityFixtures::class, CommandRows::class)
class ConnectionRepositoryTest(
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val rows: ConnectionRows,
    private val commands: CommandRows,
    private val clock: Clock,
) {
    @Nested
    inner class InItsAccount {
        @Test
        fun `saves a connection in its account, read back by id`() {
            // given
            val connection = anOpen()

            // when
            rows.insert(connection)

            // then
            for (read in listOf(
                rows.find(connection.account, connection.id),
                rows.lock(connection.account, connection.id),
            )) {
                read.shouldNotBeNull() shouldMatch connection
            }
        }

        @Test
        fun `reads none for an unknown id`() {
            // given
            val account = anAccount()
            val unknown = ConnectionId(UUID.randomUUID())

            // then
            rows.find(account, unknown).shouldBeNull()
            rows.lock(account, unknown).shouldBeNull()
        }

        @Test
        fun `another account can't read it`() {
            // given
            val connection = anOpen().also(rows::insert)
            val other = anAccount()

            // then
            rows.find(other, connection.id).shouldBeNull()
            rows.lock(other, connection.id).shouldBeNull()
        }
    }

    @Nested
    inner class AcrossAccounts {
        @Test
        fun `reads a connection by id outside any account`() {
            // given
            val connection = anOpen().also(rows::insert)

            // when
            val read = rows.findAcrossAccounts(connection.id)

            // then
            read.shouldNotBeNull() shouldMatch connection
        }

        @Test
        fun `reads none for an unknown id`() {
            // given
            rows.insert(anOpen())

            // then
            rows.findAcrossAccounts(ConnectionId(UUID.randomUUID())).shouldBeNull()
        }
    }

    @Nested
    inner class Update {
        @ParameterizedTest
        @EnumSource(ConnectionEndReason::class)
        fun `saves its end and its reason at its version, raising it`(reason: ConnectionEndReason) {
            // given
            val connection = anOpen().also(rows::insert)
            val later = clock.instant() + Duration.ofHours(1)
            connection.end(reason, later)

            // when
            val saved = rows.update(connection)

            // then
            saved.shouldBeTrue()
            val read = rows.find(connection.account, connection.id).shouldNotBeNull()
            read.endedAt shouldBe later
            read.endReason shouldBe reason
            read.version shouldBe 1
        }

        @Test
        fun `refuses a connection changed since it was read`() {
            // given
            val connection = anOpen().also(rows::insert)
            rows.update(connection)

            // when
            val saved = rows.update(connection)

            // then
            saved.shouldBeFalse()
        }
    }

    @Nested
    inner class History {
        @Test
        fun `keeps its opening and its end in its account's change history`() {
            // given
            val connection = anOpen()

            // when
            rows.insert(connection)
            connection.end(ConnectionEndReason.DISCONNECTED, clock.instant())
            rows.update(connection)

            // then
            val changes = commands.changes(connection.account)
            changes.map { it.table to it.row } shouldBe
                List(2) { "identity.connection" to connection.id.value }
            val (opened, ended) = changes
            opened.before.shouldBeNull()
            opened.after.shouldNotBeNull() shouldContain connection.id.value.toString()
            ended.before.shouldNotBeNull() shouldContain "\"end_reason\": null"
            ended.after.shouldNotBeNull() shouldContain "\"end_reason\": \"disconnected\""
        }
    }

    @Test
    fun `names its table as jOOQ does, for erasing its history`() {
        ConnectionRepository.TABLE shouldBe CONNECTION.qualifiedName.unquotedName().toString()
    }

    private fun anOpen(): Connection {
        val client = agents.aClient()
        return Connection.open(
            anAccount(),
            people.aPerson().person.id,
            client.id,
            client.redirectUris.first(),
            clock.instant(),
        )
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private infix fun Connection.shouldMatch(expected: Connection) {
        id shouldBe expected.id
        account shouldBe expected.account
        person shouldBe expected.person
        client shouldBe expected.client
        redirectUri shouldBe expected.redirectUri
        createdAt shouldBe expected.createdAt
        endedAt shouldBe expected.endedAt
        endReason shouldBe expected.endReason
        version shouldBe expected.version
    }
}
