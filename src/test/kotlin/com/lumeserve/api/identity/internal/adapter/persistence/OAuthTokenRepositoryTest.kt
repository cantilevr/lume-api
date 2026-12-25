package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.OAUTH_TOKEN
import com.lumeserve.api.identity.internal.core.domain.IssuedPair
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthTokenRows
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.jooq.DSLContext
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.Base64
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, IdentityFixtures::class)
class OAuthTokenRepositoryTest(
    private val rows: OAuthTokenRows,
    private val db: DSLContext,
    private val clock: Clock,
) {
    @Nested
    inner class FindByHash {
        @ParameterizedTest
        @EnumSource(OAuthTokenKind::class)
        fun `saves a token outside any account, read back by its value's hash and kind`(
            kind: OAuthTokenKind,
        ) {
            // given
            val pair = aPair()
            val (token, value) = pair.of(kind)

            // when
            rows.insert(token)

            // then
            rows.findByHash(value.hash(), kind).shouldNotBeNull() shouldMatch token
            rows.lock(token.id).shouldNotBeNull() shouldMatch token
        }

        @Test
        fun `keeps only the SHA-256 of the token's bytes, never the token`() {
            // given
            val pair = aPair().also(::insert)

            // then
            for (kind in OAuthTokenKind.entries) {
                val (token, value) = pair.of(kind)
                val row =
                    db
                        .selectFrom(
                            OAUTH_TOKEN,
                        ).where(OAUTH_TOKEN.ID.eq(token.id.value))
                        .fetchSingle()
                row.tokenHash.toList() shouldContainExactly sha256(value.token.value).toList()
                val columns = row.intoList().map { it?.toString() }
                columns shouldNotContain value.value
                columns shouldNotContain value.token.value
            }
        }

        @Test
        fun `finds no access token by its secret sent as a refresh token, nor the other way`() {
            // given
            val pair = aPair().also(::insert)
            val accessAsRefresh =
                OAuthTokenValue
                    .parse(
                        "lume_rt_" + pair.accessValue.token.value,
                    ).shouldNotBeNull()
            val refreshAsAccess =
                OAuthTokenValue
                    .parse(
                        "lume_at_" + pair.refreshValue.token.value,
                    ).shouldNotBeNull()

            // then
            rows.findByHash(accessAsRefresh.hash(), accessAsRefresh.kind).shouldBeNull()
            rows.findByHash(refreshAsAccess.hash(), refreshAsAccess.kind).shouldBeNull()
        }

        @Test
        fun `reads none for an unknown token or id`() {
            // given
            insert(aPair())
            val unknown = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)

            // then
            rows.findByHash(unknown.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
            rows.lock(OAuthTokenId(UUID.randomUUID())).shouldBeNull()
        }
    }

    @Nested
    inner class Update {
        @Test
        fun `saves its rotation at its version, raising it`() {
            // given
            val refresh = aPair().also(::insert).refresh
            val later = clock.instant() + Duration.ofHours(1)
            refresh.rotate(later)

            // when
            val saved = rows.update(refresh)

            // then
            saved.shouldBeTrue()
            val read = rows.lock(refresh.id).shouldNotBeNull()
            read.rotatedAt shouldBe later
            read.version shouldBe 1
        }

        @Test
        fun `refuses a token changed since it was read`() {
            // given
            val refresh = aPair().also(::insert).refresh
            rows.update(refresh)

            // when
            val saved = rows.update(refresh)

            // then
            saved.shouldBeFalse()
        }
    }

    @Nested
    inner class DeleteOf {
        @Test
        fun `deletes the connections' tokens, leaving every other connection's`() {
            // given
            val first = aPair().also(::insert)
            val second = aPair().also(::insert)
            val other = aPair().also(::insert)

            // when
            val deleted = rows.deleteOf(listOf(first.access.connection, second.access.connection))

            // then
            deleted shouldBe 4
            for (pair in listOf(first, second)) {
                rows.lock(pair.access.id).shouldBeNull()
                rows.lock(pair.refresh.id).shouldBeNull()
            }
            rows.lock(other.access.id).shouldNotBeNull()
            rows.lock(other.refresh.id).shouldNotBeNull()
        }

        @Test
        fun `deletes nothing for no connections`() {
            // given
            val pair = aPair().also(::insert)

            // when
            val deleted = rows.deleteOf(emptyList())

            // then
            deleted shouldBe 0
            rows.lock(pair.access.id).shouldNotBeNull()
        }
    }

    private fun aPair() = OAuthToken.pair(ConnectionId(UUID.randomUUID()), clock.instant())

    private fun insert(pair: IssuedPair) {
        rows.insert(pair.access)
        rows.insert(pair.refresh)
    }

    private fun IssuedPair.of(kind: OAuthTokenKind) =
        when (kind) {
            OAuthTokenKind.ACCESS -> access to accessValue
            OAuthTokenKind.REFRESH -> refresh to refreshValue
        }

    private fun sha256(token: String) =
        MessageDigest.getInstance("SHA-256").digest(Base64.getUrlDecoder().decode(token))

    private infix fun OAuthToken.shouldMatch(expected: OAuthToken) {
        id shouldBe expected.id
        connection shouldBe expected.connection
        kind shouldBe expected.kind
        tokenHash.value.toList() shouldContainExactly expected.tokenHash.value.toList()
        createdAt shouldBe expected.createdAt
        expiresAt shouldBe expected.expiresAt
        lastUsedAt shouldBe expected.lastUsedAt
        rotatedAt shouldBe expected.rotatedAt
        version shouldBe expected.version
    }
}
