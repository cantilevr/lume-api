package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.Malformed
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.Counted
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.springframework.core.ResolvableType
import java.time.Clock
import java.time.Duration

class CommandJsonTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val json: CommandJson,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `a stored result reads back as the use case's result type`() {
        // given
        val stored = json.result(Counted(runs = 2, commandIdSeen = "seen"))

        // when
        val replayed = json.replay(stored, ResolvableType.forClass(Counted::class.java))

        // then
        replayed shouldBe Counted(runs = 2, commandIdSeen = "seen")
    }

    @Test
    fun `a Unit result is stored as null and reads back as Unit`() {
        // given
        val stored = json.result(Unit)

        // when
        val replayed = json.replay(stored, ResolvableType.forClass(Unit::class.java))

        // then
        stored shouldBe """{"result":null}"""
        replayed shouldBe Unit
    }

    @Test
    fun `a stored result that no longer reads as the result type is answered already done`() {
        // given
        val stored = json.result("not a Counted")

        // when
        val result = attempt { json.replay(stored, ResolvableType.forClass(Counted::class.java)) }

        // then
        refusalCode(result) shouldBe "command.already_done"
    }

    @Test
    fun `every kind of refusal is stored and thrown again as it was`() {
        // given
        val refusals =
            listOf(
                Refused("fixture.widget.refused", mapOf("name" to "a widget")),
                Invalid(
                    listOf(FieldError("name", ErrorCode("fixture.name.blank"), mapOf("max" to 3))),
                ),
                Malformed("fixture.widget.malformed", mapOf("header" to "x")),
                Unauthenticated("fixture.widget.unknown", mapOf("as" to "u")),
                NotFound("fixture.widget.missing", mapOf("id" to "w")),
                NotAllowed("fixture.widget.denied", mapOf("who" to "p")),
                Conflict("fixture.widget.taken", mapOf("by" to "q")),
            )

        // when
        val replayed = refusals.map { replayOf(it) }

        // then
        replayed.zip(refusals).forEach { (again, first) ->
            again.javaClass shouldBe first.javaClass
            again.code shouldBe first.code
            again.params shouldBe first.params
        }
        (replayed[1] as Invalid).errors shouldBe (refusals[1] as Invalid).errors
    }

    @Test
    fun `a try later is never stored`() {
        // when, then
        shouldThrow<IllegalArgumentException> {
            json.refusal(TryLater("fixture.widget.busy", Duration.ofSeconds(2)))
        }
    }

    private fun replayOf(refusal: Refusal): Refusal {
        val stored = json.refusal(refusal)
        val thrown = attempt { json.replay(stored, ResolvableType.forClass(Counted::class.java)) }
        return thrown.exceptionOrNull().shouldBeInstanceOf<Refusal>()
    }
}
