package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.module.NestedWidgets
import com.lumeserve.api.platform.testing.fixtures.module.Widgets
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class)
class InAccountAspectTest(
    private val widgets: Widgets,
    private val nested: NestedWidgets,
) {
    @Test
    fun `a call can join a transaction in its own account`() {
        // given
        val mine = anAccount()
        val id = widgets.add(mine, "mine")

        // when
        val name = nested.nameOfInside(mine, mine, id)

        // then
        name shouldBe "mine"
    }

    @Test
    fun `a call can't join a transaction in another account`() {
        // given
        val mine = anAccount()
        val theirs = anAccount()
        val id = widgets.add(mine, "mine")

        // when
        val refused = shouldThrowAny { nested.nameOfInside(theirs, mine, id) }

        // then
        refused.reason shouldContain "would join a transaction in"
    }

    @Test
    fun `an outside call joins a transaction in an account`() {
        // given
        val mine = anAccount()
        widgets.add(mine, "mine")

        // when
        val count = nested.countOutsideInside(mine)

        // then
        count shouldBe 1
    }

    @Test
    fun `a call in an account can't join a transaction outside any`() {
        // given
        val mine = anAccount()
        val id = widgets.add(mine, "mine")

        // when
        val refused = shouldThrowAny { nested.nameOfInsideOutside(mine, id) }

        // then
        refused.reason shouldContain "would join a transaction in Outside"
    }

    @Test
    fun `a new transaction doesn't take the account of the one around it`() {
        // given
        val mine = anAccount()

        // when
        val refused = shouldThrowAny { nested.countInNewTransactionInside(mine) }

        // then
        refused.reason shouldContain "before any account was set"
    }

    @Test
    fun `an @InAccount parameter that isn't an AccountId is refused`() {
        // given
        val person = PersonId(UUID.randomUUID())

        // when
        val refused = shouldThrowAny { nested.countAsPerson(person) }

        // then
        refused.reason shouldContain "isn't a non-null AccountId"
    }

    @Test
    fun `an @InAccount parameter that may be null is refused`() {
        // given
        val account = anAccount()

        // when
        val refused = shouldThrowAny { nested.countInMaybeAccount(account) }

        // then
        refused.reason shouldContain "isn't a non-null AccountId"
    }

    @Test
    fun `a call across every account is outside any account, with the admin setting`() {
        // when
        val admin = widgets.adminSetting()
        val account = widgets.accountSettingEvery()

        // then
        admin shouldBe "on"
        account shouldBe "outside"
    }

    @Test
    fun `the admin setting ends with its transaction`() {
        // given
        val mine = anAccount()

        // when
        val after = (1..5).map { widgets.adminSetting().let { widgets.adminSettingIn(mine) } }

        // then
        after.forEach { it shouldNotBe "on" }
    }

    @Test
    fun `a call across every account joins a transaction across every account`() {
        // when
        val setting = nested.adminSettingInsideEvery()

        // then
        setting shouldBe "on"
    }

    @Test
    fun `an outside call can't join a transaction across every account`() {
        // when
        val refused = shouldThrowAny { nested.countOutsideInsideEvery() }

        // then
        refused.reason shouldContain "asks for Outside but would join a transaction in Every"
    }

    @Test
    fun `a call across every account can't join a transaction in an account`() {
        // given
        val mine = anAccount()

        // when
        val refused = shouldThrowAny { nested.adminSettingInside(mine) }

        // then
        refused.reason shouldContain "asks for Every but would join a transaction in"
    }

    @Test
    fun `a call in an account can't join a transaction across every account`() {
        // given
        val mine = anAccount()
        val id = widgets.add(mine, "mine")

        // when
        val refused = shouldThrowAny { nested.nameOfInsideEvery(mine, id) }

        // then
        refused.reason shouldContain "would join a transaction in Every"
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
