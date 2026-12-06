package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.error.Unauthenticated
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
    inner class Use {
        @Test
        fun `marks a live link used`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)
            val later = now + Duration.ofMinutes(14)

            // when
            link.use(later)

            // then
            link.usedAt shouldBe later
            link.isOpen.shouldBeFalse()
        }

        @Test
        fun `is live for its purpose's lifetime`() {
            // given
            val signIn = anIssuedLink(LinkPurpose.SIGN_IN)
            val invite = anIssuedLink(LinkPurpose.INVITE)

            // then
            signIn.isLive(now + Duration.ofMinutes(15) - Duration.ofSeconds(1)).shouldBeTrue()
            signIn.isLive(now + Duration.ofMinutes(15)).shouldBeFalse()
            invite.isLive(now + Duration.ofDays(7) - Duration.ofSeconds(1)).shouldBeTrue()
            invite.isLive(now + Duration.ofDays(7)).shouldBeFalse()
        }

        @Test
        fun `refuses a requested link`() {
            // given
            val link = aLink(LinkPurpose.SIGN_IN)

            assertInvalid(link, now)
        }

        @Test
        fun `refuses a used link`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)
            link.use(now)

            assertInvalid(link, now)
        }

        @Test
        fun `refuses a cancelled link`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)
            link.cancel(now)

            assertInvalid(link, now)
        }

        @Test
        fun `refuses an expired link`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)

            assertInvalid(link, now + Duration.ofMinutes(15))
        }

        private fun assertInvalid(
            link: MagicLink,
            at: Instant,
        ) {
            // when
            val refused = shouldThrow<Unauthenticated> { link.use(at) }

            // then
            refused.code.key shouldBe "identity.link.invalid"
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

    @Nested
    inner class Death {
        @Test
        fun `an issued link is dead once it expires, and not before`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)
            val expiry = now + Duration.ofMinutes(15)

            // then
            link.deadSince shouldBe expiry
            link.isDead(expiry - Duration.ofNanos(1000)).shouldBeFalse()
            link.isDead(expiry).shouldBeTrue()
        }

        @Test
        fun `a used link is dead from its use`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)
            val used = now + Duration.ofMinutes(1)

            // when
            link.use(used)

            // then
            link.deadSince shouldBe used
        }

        @Test
        fun `a cancelled link is dead from its cancelling, issued or not`() {
            // given
            val issued = anIssuedLink(LinkPurpose.INVITE)
            val unissued = aLink(LinkPurpose.INVITE)
            val cancelled = now + Duration.ofHours(2)

            // when
            issued.cancel(cancelled)
            unissued.cancel(cancelled)

            // then
            issued.deadSince shouldBe cancelled
            unissued.deadSince shouldBe cancelled
        }

        @Test
        fun `a link never issued is dead a day after it was requested`() {
            // given
            val link = aLink(LinkPurpose.SIGN_IN)

            // then
            link.deadSince shouldBe now + Duration.ofDays(1)
            link.isDead(now + Duration.ofHours(23)).shouldBeFalse()
            link.isDead(now + Duration.ofDays(1)).shouldBeTrue()
        }

        @Test
        fun `a link issued again lives on from its new expiry`() {
            // given
            val link = anIssuedLink(LinkPurpose.SIGN_IN)
            val again = now + Duration.ofDays(2)

            // when
            link.issue(Token.generate().hash(), again)

            // then
            link.deadSince shouldBe again + Duration.ofMinutes(15)
        }
    }

    private fun anIssuedLink(purpose: LinkPurpose) =
        aLink(purpose).also { it.issue(Token.generate().hash(), now) }

    private fun aLink(purpose: LinkPurpose) =
        MagicLink.request(PersonId(UUID.randomUUID()), purpose, now)
}
