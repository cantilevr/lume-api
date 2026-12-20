package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.ClientRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.util.concurrent.atomic.AtomicInteger

@Import(IdentityFixtures::class)
class RegisterClientTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val clients: ClientRows,
    private val meters: MeterRegistry,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `registers a client with its name and redirect URIs, outside any account`() {
        // given
        val redirects = listOf(uri("https://agent.example/callback"), uri("http://localhost/cb"))

        // when
        val client = register(ClientName.of("My agent"), redirects)

        // then
        client.clientId.value shouldStartWith "lume-client-"
        val saved = clients.find(client.id).shouldNotBeNull()
        saved.clientId shouldBe client.clientId
        saved.kind shouldBe OAuthClientKind.REGISTERED
        saved.name.value shouldBe "My agent"
        saved.redirectUris shouldContainExactly redirects
        saved.createdAt shouldBe clock.instant()
    }

    @Test
    fun `a client with no name is named after its first redirect URI's host`() {
        // when
        val client =
            register(
                null,
                listOf(uri("https://first.example/cb"), uri("https://second.example/cb")),
            )

        // then
        clients
            .find(client.id)
            .shouldNotBeNull()
            .name.value shouldBe "first.example"
    }

    @Test
    fun `a caller with no address, from inside the cluster, isn't limited`() {
        // when
        val registered = (0..LIMIT).map { register(caller = null) }

        // then
        registered.map { it.clientId }.distinct().size shouldBe LIMIT + 1
    }

    // The only test that goes over the limit, so lume.limit.refused moves for it alone.
    @Test
    fun `over 100 in the hour from one address is refused and counted, another passes`() {
        // given
        val address = anAddress()
        repeat(LIMIT) { register(caller = address) }
        val refused = refusedCount()

        // when
        val failure = shouldThrow<TryLater> { register(caller = address) }
        val another = register(caller = anAddress())

        // then
        failure.code.key shouldBe "request.too_many"
        (failure.retryAfter.seconds > 0) shouldBe true
        refusedCount() shouldBe refused + 1
        clients.find(another.id).shouldNotBeNull()
    }

    private fun register(
        name: ClientName? = ClientName.of("Test agent"),
        redirectUris: List<RedirectUri> = listOf(uri("https://agent.example/callback")),
        caller: String? = anAddress(),
    ) = send(RegisterClient.Command(name, redirectUris, caller), by = AnonymousActor)

    private fun refusedCount(): Double =
        meters
            .find("lume.limit.refused")
            .tag("rule", "client-registrations")
            .counter()
            ?.count() ?: 0.0

    private fun uri(value: String) = RedirectUri.of(value)

    private fun anAddress(): String {
        val n = next.incrementAndGet()
        return "203.0.${n / 256}.${n % 256}"
    }

    private companion object {
        const val LIMIT = 100
        val next = AtomicInteger()
    }
}
