package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AdminCallController
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.identity.testing.AgentCallController
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.security.AgentCalls
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@Import(
    IdentityFixtures::class,
    CallController::class,
    AdminCallController::class,
    AgentCallController::class,
    CachedController::class,
)
class SecurityHeadersTest(
    client: RestTestClient,
) : WebTest(client) {
    @Test
    fun `an answer carries the security headers`() {
        // when
        val response = client.get().uri(PATH).exchange()

        // then
        response.expectStatus().isOk
        response.carriesTheSecurityHeaders()
    }

    @Test
    fun `a refusal carries them`() {
        // when
        val response =
            client
                .get()
                .uri(PATH)
                .headers(SessionBuilder.withCookie(Token.generate()))
                .exchange()

        // then
        response.expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED)
        response.carriesTheSecurityHeaders()
    }

    @Test
    fun `a path nothing answers carries them`() {
        // when
        val response = client.get().uri("/nothing/here").exchange()

        // then
        response.expectStatus().isNotFound
        response.carriesTheSecurityHeaders()
    }

    @Test
    fun `no-store replaces a controller's own Cache-Control`() {
        // when
        val response = client.get().uri(CachedController.PATH).exchange()

        // then
        response.expectStatus().isOk
        response.carriesTheSecurityHeaders()
    }

    @Test
    fun `a refusal from another origin carries them`() {
        // when
        val response =
            client
                .get()
                .uri(PATH)
                .header(HttpHeaders.ORIGIN, "https://elsewhere.test")
                .exchange()

        // then
        response.expectStatus().isEqualTo(HttpStatus.FORBIDDEN)
        response.carriesTheSecurityHeaders()
    }

    @Test
    fun `admin's answers and refusals carry them`() {
        // when
        val answered =
            client
                .get()
                .uri(AdminCallController.PATH)
                .headers { it.set(AdminKey.HEADER, AdminKey.VALUE) }
                .exchange()
        val refused = client.get().uri(AdminCallController.PATH).exchange()

        // then
        answered.expectStatus().isOk
        answered.carriesTheSecurityHeaders()
        refused.expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED)
        refused.carriesTheSecurityHeaders()
    }

    @Test
    fun `the agents' answers and refusals carry them`() {
        // when
        val answered = client.get().uri(AgentCallController.WELL_KNOWN).exchange()
        val refused = client.post().uri(AgentCalls.MCP).exchange()

        // then
        answered.expectStatus().isOk
        answered.carriesTheSecurityHeaders()
        refused.expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED)
        refused.carriesTheSecurityHeaders()
    }

    private fun RestTestClient.ResponseSpec.carriesTheSecurityHeaders() {
        expectHeader()
            .valueEquals("X-Content-Type-Options", "nosniff")
            .expectHeader()
            .valueEquals("X-Frame-Options", "DENY")
            .expectHeader()
            .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
            .expectHeader()
            .valueEquals("Referrer-Policy", "no-referrer")
            .expectHeader()
            .valueEquals("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
    }

    private companion object {
        const val PATH = "/fixture/call"
    }
}

@RestController
@TestComponent
class CachedController {
    @GetMapping(PATH)
    fun cached(): ResponseEntity<String> =
        ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "max-age=3600").body("cached")

    companion object {
        const val PATH = "/fixture/cached"
    }
}
