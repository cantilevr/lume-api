package com.lumeserve.api.identity.internal.adapter.job

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.AuthorizationRequest
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.SweptRows
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.UuidV7
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import

@Isolated
@Import(IdentityFixtures::class)
class OAuthSweepTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val rows: SweptRows,
    private val sweep: OAuthSweep,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `deletes dead OAuth data, as System, answering how many rows went`() {
        // given
        val created = clock.now() - Authorization.KEPT_DEAD - Authorization.LIFETIME
        val dead =
            Authorization(
                AuthorizationId(UuidV7.next(clock)),
                AuthorizationRequest(
                    ClientIdentifier.parse("https://agent.example/client.json"),
                    ClientName.of("Test agent"),
                    null,
                    RedirectUri.of("https://agent.example/callback"),
                    CodeChallenge.of("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"),
                    null,
                ),
                created,
                created + Authorization.LIFETIME,
                approval = null,
                usedAt = null,
                deniedAt = null,
                version = 0,
            )
        rows.insert(dead)

        // when
        val count = sweep.run()

        // then
        rows.authorizationsLeftOf(listOf(dead.id)).shouldBeEmpty()
        count.shouldNotBeNull() shouldBeGreaterThanOrEqual 1
    }
}
