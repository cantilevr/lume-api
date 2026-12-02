package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class MagicLinkTest {
    private val now = Instant.parse("2026-12-02T10:00:00Z")

    @Nested
    inner class Request {
        @Test
        fun `makes an open link with no token`() {
            // when
            val link = aLink(LinkPurpose.INVITE)

            // then
            link.isOpen.shouldBeTrue()
            link.tokenHash.shouldBeNull()
            link.issuedAt.shouldBeNull()
            link.expiresAt.shouldBeNull()
            link.createdAt shouldBe now
        }
    }

    @Nested
    inner class Issue {
        @Test
        fun `stores the hash and starts the purpose's lifetime`() {
            // given
            val signIn = aLink(LinkPurpose.SIGN_IN)
            val invite = aLink(LinkPurpose.INVITE)
            val hash = Token.generate().hash()
            val later = now + Duration.ofMinutes(2)

            // when
            signIn.issue(hash, later)
            invite.issue(hash, later)

            // then
            signIn.tokenHash shouldBe hash
            signIn.issuedAt shouldBe later
            signIn.expiresAt shouldBe later + Duration.ofMinutes(15)
            invite.expiresAt shouldBe later + Duration.ofDays(7)
        }

        @Test
        fun `issues an issued link again, replacing the token and restarting the lifetime`() {
            // given
            val link = aLink(LinkPurpose.SIGN_IN)
            link.issue(Token.generate().hash(), now)
            val second = Token.generate().hash()
            val later = now + Duration.ofHours(1)

            // when
            link.issue(second, later)

            // then
            link.tokenHash shouldBe second
            link.expiresAt shouldBe later + Duration.ofMinutes(15)
        }

        @Test
        fun `can't issue a cancelled link`() {
            // given
            val link = aLink(LinkPurpose.SIGN_IN)
            link.cancel(now)

            // when
            val refused =
                shouldThrow<IllegalStateException> { link.issue(Token.generate().hash(), now) }

            // then
            refused.message shouldBe "${link.id} is used or cancelled, so it can't be issued"
        }
    }

    @Nested
    inner class Cancel {
        @Test
        fun `closes the link`() {
            // given
            val link = aLink(LinkPurpose.INVITE)

            // when
            link.cancel(now)

            // then
            link.isOpen.shouldBeFalse()
            link.cancelledAt shouldBe now
        }

        @Test
        fun `can't cancel a closed link`() {
            // given
            val link = aLink(LinkPurpose.INVITE)
            link.cancel(now)

            // when
            val refused = shouldThrow<IllegalStateException> { link.cancel(now) }

            // then
            refused.message shouldBe "${link.id} is already used or cancelled"
        }
    }

    private fun aLink(purpose: LinkPurpose) =
        MagicLink.request(PersonId(UUID.randomUUID()), purpose, now)
}
