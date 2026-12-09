package com.lumeserve.api.platform.persistence

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.postgresql.util.PSQLException
import org.postgresql.util.ServerErrorMessage
import org.springframework.dao.DuplicateKeyException

class ConstraintsTest {
    @Nested
    inner class Violates {
        @Test
        fun `answers true for the constraint the database names`() {
            // given
            val duplicate = duplicateOn("wine_grape_grape_key")

            // when
            val violates = duplicate.violates("wine_grape_grape_key")

            // then
            violates shouldBe true
        }

        @Test
        fun `answers false for another constraint`() {
            // given
            val duplicate = duplicateOn("wine_pkey")

            // when
            val violates = duplicate.violates("wine_grape_grape_key")

            // then
            violates shouldBe false
        }

        @Test
        fun `answers false when no driver error names a constraint`() {
            // given
            val duplicate = DuplicateKeyException("duplicate key", IllegalStateException())

            // when
            val violates = duplicate.violates("wine_grape_grape_key")

            // then
            violates shouldBe false
        }
    }

    private fun duplicateOn(constraint: String): DuplicateKeyException {
        val message =
            ServerErrorMessage("SERROR\u0000C23505\u0000Mduplicate key\u0000n$constraint\u0000")
        return DuplicateKeyException("duplicate key", RuntimeException(PSQLException(message)))
    }
}
