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
        fun `the admin key in Lume-Api-Key makes the caller the admin actor`() {
            // given
            val key = AdminKey.VALUE

            // when
            val response = call(AdminCallController.PATH, key, header = "Lume-Api-Key")

            // then
            val seen =
                response
                    .expectStatus()
                    .isOk
                    .expectBody<CallSeen>()
                    .returnResult()
                    .responseBody
            seen?.actor shouldBe AdminActor.toString()
        }

        @Test
        fun `a wrong key is refused with auth required`() {
            // given
            val key = "not-the-admin-key"

            // when
            val response = call(AdminCallController.PATH, key)

            // then
            response.refused(AdminCallController.PATH)
        }

        @Test
        fun `the key's hash is not the key, and is refused with auth required`() {
            // given
            val key = AdminKey.HASH

            // when
            val response = call(AdminCallController.PATH, key)

            // then
            response.refused(AdminCallController.PATH)
        }

        @Test
        fun `no key is refused with auth required`() {
            // given
            val key = null

            // when
            val response = call(AdminCallController.PATH, key)

            // then
            response.refused(AdminCallController.PATH)
        }

        @Test
        fun `the key in X-Api-Key alone is refused with auth required`() {
            // given
            val key = AdminKey.VALUE

            // when
            val response = call(AdminCallController.PATH, key, header = "X-Api-Key")

            // then
            response.refused(AdminCallController.PATH)
        }
    }

    @Nested
    inner class `Outside admin` {
        @Test
        fun `the admin key is refused with auth required`() {
            // given
            val key = AdminKey.VALUE

            // when
            val response = call(OUTSIDE, key)

            // then
            response.refused(OUTSIDE)
        }

        @Test
        fun `a wrong key is refused with auth required`() {
            // given
            val key = "not-the-admin-key"

            // when
            val response = call(OUTSIDE, key)

            // then
            response.refused(OUTSIDE)
        }
    }

    private fun call(
        path: String,
        key: String?,
        header: String = AdminKey.HEADER,
    ): RestTestClient.ResponseSpec =
        client
            .get()
            .uri(path)
            .headers { headers -> key?.let { headers.set(header, it) } }
            .exchange()

    private fun RestTestClient.ResponseSpec.refused(path: String) {
        expectStatus()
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
    }
}
