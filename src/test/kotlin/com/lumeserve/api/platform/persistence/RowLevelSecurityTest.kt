package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.fixture.module.Widgets
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@SpringBootTest
@Import(TestDatabase::class)
class RowLevelSecurityTest(
    private val widgets: Widgets,
    private val db: DSLContext,
) {
    @Test
    fun `a row can't be read from another account`() {
        // given
        val mine = anAccount()
        val theirs = anAccount()
        val id = widgets.add(mine, "mine")

        // when
        val seenByThem = widgets.nameOf(theirs, id)

        // then
        seenByThem shouldBe null
        widgets.nameOf(mine, id) shouldBe "mine"
    }

    @Test
    fun `a row can't be changed or deleted from another account`() {
        // given
        val mine = anAccount()
        val theirs = anAccount()
        val id = widgets.add(mine, "mine")

        // when
        val renamed = widgets.rename(theirs, id, "theirs")
        val removed = widgets.remove(theirs, id)

        // then
        renamed shouldBe 0
        removed shouldBe 0
        widgets.nameOf(mine, id) shouldBe "mine"
    }

    @Test
    fun `a row can't be written carrying another account's id`() {
        // given
        val mine = anAccount()
        val theirs = anAccount()

        // when
        val refused =
            shouldThrowAny { widgets.add(theirs, "mine", carrying = mine) }

        // then
        refused.reason shouldContain "row-level security"
    }

    @Test
    fun `reading an account's table outside any account fails`() {
        // when
        val refused = shouldThrowAny { widgets.countOutside() }

        // then
        refused.reason shouldContain "outside any account"
    }

    @Test
    fun `reading an account's table before any account is set fails`() {
        // when
        val refused =
            shouldThrowAny {
                db.fetch("select * from test_module.widget")
            }

        // then
        refused.reason shouldContain "before any account was set"
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
