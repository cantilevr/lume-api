package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.net.URLEncoder
import java.time.Duration
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class DenyAuthorizationTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val authorizations: AuthorizationRows,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `marks it denied and answers the redirect URI with access_denied, its state and iss`() {
        // given
        val authorization =
            agents.aPendingAuthorization(agents.aClient(), state = "agent state").authorization

        // when
        val redirectTo = deny(authorization.id)

        // then
        redirectTo shouldBe "$CALLBACK?error=access_denied&state=agent+state&iss=${encode(ISSUER)}"
        authorizations
            .find(authorization.id)
            .shouldNotBeNull()
            .deniedAt shouldBe clock.instant()
    }

    @Test
    fun `sends no state when the agent sent none, and keeps the redirect URI's own query`() {
        // given
        val withQuery = RedirectUri.of("$CALLBACK?session=1")
        val client = agents.aClient(redirectUris = listOf(withQuery))
        val authorization = agents.aPendingAuthorization(client).authorization

        // when
        val redirectTo = deny(authorization.id)

        // then
        redirectTo shouldBe "$CALLBACK?session=1&error=access_denied&iss=${encode(ISSUER)}"
    }

    @Test
    fun `refuses an unknown authorization as not found`() {
        // when
        val refused = shouldThrow<NotFound> { deny(AuthorizationId(UUID.randomUUID())) }

        // then
        refused.code.key shouldBe "identity.authorization.not_found"
    }

    @Test
    fun `refuses one already answered as answered`() {
        // given
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization
        deny(authorization.id)

        // when
        val refused = shouldThrow<Refused> { deny(authorization.id) }

        // then
        refused.code.key shouldBe "identity.authorization.answered"
    }

    @Test
    fun `refuses the anonymous actor`() {
        // given
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization

        // when / then
        shouldThrow<Unauthenticated> {
            send(DenyAuthorization.Command(authorization.id), by = AnonymousActor)
        }
    }

    @Nested
    @Isolated
    inner class `After its 10 minutes` {
        @Test
        fun `refuses one whose 10 minutes are up as expired, leaving it undenied`() {
            // given
            val authorization = agents.aPendingAuthorization(agents.aClient()).authorization
            clock.advance(Duration.ofMinutes(10))

            // when
            val refused = shouldThrow<Refused> { deny(authorization.id) }

            // then
            refused.code.key shouldBe "identity.authorization.expired"
            authorizations
                .find(authorization.id)
                .shouldNotBeNull()
                .deniedAt
                .shouldBeNull()
        }
    }

    private fun deny(id: AuthorizationId) =
        send(DenyAuthorization.Command(id), by = people.aPerson().actor)

    private fun encode(text: String) = URLEncoder.encode(text, UTF_8)

    private companion object {
        const val ISSUER = "https://api.lumeserve.test"
        const val CALLBACK = "https://agent.example/callback"
    }
}
