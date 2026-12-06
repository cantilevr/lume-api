package com.lumeserve.api.identity.internal.adapter.job

import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SweptRows
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.PersonId
import com.lumeserve.api.shared.UuidV7
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.time.Instant

@Isolated
@Import(IdentityFixtures::class)
class EndedSessionSweepTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val rows: SweptRows,
    private val sweep: EndedSessionSweep,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `deletes sessions ended over 30 days ago, and nothing else, agreeing with the domain`() {
        // given
        val cutoff = clock.now() - Session.KEPT_ENDED
        val unusedSince = cutoff - Session.LIFETIME
        val gone =
            listOf(
                aSession(ended = cutoff),
                aSession(lastUsed = unusedSince),
                aSession(lastUsed = unusedSince, ended = cutoff + TICK),
            )
        val kept =
            listOf(
                aSession(ended = cutoff + TICK),
                aSession(lastUsed = unusedSince + TICK),
                aSession(lastUsed = unusedSince + TICK, ended = clock.now()),
                aSession(),
            )
        rows.insert(*(gone + kept).toTypedArray())

        // when
        val count = sweep.run()

        // then
        val left = rows.sessionsLeftOf((gone + kept).map { it.id })
        left shouldContainExactlyInAnyOrder kept.map { it.id }
        (gone + kept).forEach { (it.id in left) shouldBe it.endedSince.isAfter(cutoff) }
        count.shouldNotBeNull() shouldBeGreaterThanOrEqual gone.size
    }

    private val person: PersonId by lazy { people.aPerson().person.id }

    private fun aSession(
        lastUsed: Instant = clock.now(),
        ended: Instant? = null,
    ) = Session(
        SessionId(UuidV7.next(clock)),
        person,
        Token.generate().hash(),
        "lume-test",
        lastUsed - Duration.ofDays(1),
        lastUsed,
        ended,
        version = 0,
    )

    private companion object {
        val TICK: Duration = Duration.ofNanos(1_000)
    }
}
