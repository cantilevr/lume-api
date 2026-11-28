package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import com.lumeserve.api.platform.testing.fixtures.TestCredentials
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.util.UUID

@Import(CallController::class, TestCredentials::class)
class ActorsOverHttpTest(
    client: RestTestClient,
) : WebTest(client) {
    @Test
    fun `the actor Spring Security found reaches the current call`() {
        // given
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

        // when
        val asPerson = callSeen("${person.person.value} ${person.session.value}")
        val asAdmin = callSeen("admin")
        val asNobody = callSeen(null)

        // then
        asPerson.actor shouldBe person.toString()
        asAdmin.actor shouldBe AdminActor.toString()
        asNobody.actor shouldBe AnonymousActor.toString()
    }

    private fun callSeen(actor: String?): CallSeen =
        checkNotNull(
            client
                .get()
                .uri("/fixture/call")
                .headers { h -> actor?.let { h.set(TestCredentials.HEADER, it) } }
                .exchange()
                .expectStatus()
                .isOk
                .expectBody<CallSeen>()
                .returnResult()
                .responseBody,
        )
}
