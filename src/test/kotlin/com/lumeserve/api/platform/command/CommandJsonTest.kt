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
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.Counted
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.platform.web.Change
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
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
                Malformed(
                    "fixture.widget.malformed",
                    mapOf("header" to "x"),
                    listOf(FieldError("ids[1]", ErrorCode("fixture.field.malformed"))),
                ),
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
        (replayed[2] as Malformed).errors shouldBe (refusals[2] as Malformed).errors
    }

    @Test
    fun `a try later is never stored`() {
        // when, then
        shouldThrow<IllegalArgumentException> {
            json.refusal(TryLater("fixture.widget.busy", Duration.ofSeconds(2)))
        }
    }

    @Test
    fun `an unavailable is never stored`() {
        // when, then
        shouldThrow<IllegalArgumentException> {
            json.refusal(Unavailable("server.unavailable"))
        }
    }

    @Test
    fun `a field kept, cleared or set hashes differently`() {
        // when
        val kept = json.hash(NAME, Renamed(Change.Keep))
        val cleared = json.hash(NAME, Renamed(Change.Clear))
        val set = json.hash(NAME, Renamed(Change.Set("Tasca")))

        // then
        kept shouldNotBe cleared
        kept shouldNotBe set
        cleared shouldNotBe set
    }

    @Test
    fun `a field set to the same value hashes the same, and to another value differently`() {
        // when
        val first = json.hash(NAME, Renamed(Change.Set("Tasca")))
        val again = json.hash(NAME, Renamed(Change.Set("Tasca")))
        val other = json.hash(NAME, Renamed(Change.Set("Taberna")))

        // then
        first shouldBe again
        first shouldNotBe other
    }

    private data class Renamed(
        val name: Change<String?>,
    )

    private fun replayOf(refusal: Refusal): Refusal {
        val stored = json.refusal(refusal)
        val thrown = attempt { json.replay(stored, ResolvableType.forClass(Counted::class.java)) }
        return thrown.exceptionOrNull().shouldBeInstanceOf<Refusal>()
    }

    private companion object {
        const val NAME = "fixture:widgets:rename"
    }
}
