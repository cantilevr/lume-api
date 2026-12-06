package com.lumeserve.api.identity.internal.adapter.job

import com.lumeserve.api.identity.internal.core.domain.LinkPurpose
import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SweptRows
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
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
class DeadLinkSweepTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val rows: SweptRows,
    private val sweep: DeadLinkSweep,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `deletes links dead for over a day, and nothing else, agreeing with the domain`() {
        // given
        val cutoff = clock.now() - MagicLink.KEPT_DEAD
        val gone =
            listOf(
                aLink(used = cutoff),
                aLink(cancelled = cutoff - TICK),
                aLink(expires = cutoff),
                aLink(created = cutoff - MagicLink.NEVER_ISSUED, issued = false),
                aLink(created = cutoff, issued = false, cancelled = cutoff),
            )
        val kept =
            listOf(
                aLink(used = cutoff + TICK),
                aLink(cancelled = cutoff + TICK),
                aLink(expires = cutoff + TICK),
                aLink(created = cutoff - MagicLink.NEVER_ISSUED + TICK, issued = false),
                aLink(created = cutoff, issued = false, cancelled = cutoff + TICK),
                aLink(created = clock.now(), expires = clock.now() + LIVE),
            )
        rows.insert(*(gone + kept).toTypedArray())

        // when
        val count = sweep.run()

        // then
        val left = rows.linksLeftOf((gone + kept).map { it.id })
        left shouldContainExactlyInAnyOrder kept.map { it.id }
        (gone + kept).forEach { (it.id in left) shouldBe !it.isDead(cutoff) }
        count.shouldNotBeNull() shouldBeGreaterThanOrEqual gone.size
    }

    private val person: PersonId by lazy { people.aPerson().person.id }

    private fun aLink(
        created: Instant = clock.now() - Duration.ofDays(OLD_DAYS),
        issued: Boolean = true,
        expires: Instant = clock.now() + LIVE,
        used: Instant? = null,
        cancelled: Instant? = null,
    ): MagicLink {
        val issuedAt = created.takeIf { issued }
        return MagicLink(
            MagicLinkId.new(clock),
            person,
            LinkPurpose.SIGN_IN,
            created,
            Token.generate().hash().takeIf { issued },
            issuedAt,
            expires.takeIf { issued },
            used,
            cancelled,
            version = 0,
        )
    }

    private companion object {
        val TICK: Duration = Duration.ofNanos(1_000)
        val LIVE: Duration = Duration.ofDays(7)
        const val OLD_DAYS = 10L
    }
}
