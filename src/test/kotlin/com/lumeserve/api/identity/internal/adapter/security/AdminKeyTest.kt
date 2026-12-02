package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.testing.AdminCallController
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(AdminCallController::class, CallController::class)
class AdminKeyTest(
    client: RestTestClient,
) : WebTest(client) {
    @Nested
    inner class `On admin` {
        @Test
        fun `the admin key makes the caller the admin actor`() {
            // given
            val key = AdminKey.VALUE

            // when
            val call =
                client
                    .get()
                    .uri(AdminCallController.PATH)
                    .header(AdminKey.HEADER, key)
                    .exchange()
                    .expectStatus()
                    .isOk
                    .expectBody<CallSeen>()
                    .returnResult()
                    .responseBody

            // then
            call?.actor shouldBe AdminActor.toString()
        }

        @Test
        fun `a wrong key is refused with auth required`() {
            refused(AdminCallController.PATH, "not-the-admin-key")
        }

        @Test
        fun `the key's hash is not the key, and is refused with auth required`() {
            refused(AdminCallController.PATH, HASH)
        }

        @Test
        fun `no key is refused with auth required`() {
            refused(AdminCallController.PATH, key = null)
        }
    }

    @Nested
    inner class `Outside admin` {
        @Test
        fun `the admin key is refused with auth required`() {
            refused(OUTSIDE, AdminKey.VALUE)
        }

        @Test
        fun `a wrong key is refused with auth required`() {
            refused(OUTSIDE, "not-the-admin-key")
        }
    }

    private fun refused(
        path: String,
        key: String?,
    ) {
        client
            .get()
            .uri(path)
            .headers { headers -> key?.let { headers.set(AdminKey.HEADER, it) } }
            .exchange()
            .expectStatus()
            .isUnauthorized
            .expectHeader()
            .contentType("application/problem+json")
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo(401)
            .jsonPath("$.code")
            .isEqualTo("auth.required")
            .jsonPath("$.instance")
            .isEqualTo(path)
    }

    private companion object {
        const val OUTSIDE = "/fixture/call"
        const val HASH = "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f628"
    }
}
