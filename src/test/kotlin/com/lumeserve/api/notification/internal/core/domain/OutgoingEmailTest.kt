package com.lumeserve.api.notification.internal.core.domain

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.MagicLinkId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class OutgoingEmailTest {
    private val link = MagicLinkId(UUID.fromString("019adf6e-1c2b-7000-8000-000000000001"))
    private val issuedAt = Instant.parse("2026-12-02T10:15:30.123456Z")

    @Test
    fun `its key is made from the link and when it was issued, to the microsecond`() {
        // when
        val key = anEmail(issuedAt).idempotencyKey()

        // then
        key shouldBe "sign-in-email:019adf6e-1c2b-7000-8000-000000000001:1796206530123456"
    }

    @Test
    fun `a retry of the same issue keeps its key, and a new issue gets a new one`() {
        // when
        val retried = anEmail(issuedAt).idempotencyKey()
        val reissued = anEmail(issuedAt.plusMillis(1)).idempotencyKey()

        // then
        retried shouldBe anEmail(issuedAt).idempotencyKey()
        reissued shouldNotBe retried
    }

    @Test
    fun `it never prints its content, which holds the token`() {
        // when
        val printed = anEmail(issuedAt).toString()

        // then
        printed shouldNotContain "secret-token"
        printed shouldNotContain "ana@"
    }

    private fun anEmail(issuedAt: Instant) =
        OutgoingEmail(
            Email.of("ana@example.com"),
            "Subject",
            "<a href=\"x#token=secret-token\">",
            "x#token=secret-token",
            link,
            issuedAt,
        )
}
