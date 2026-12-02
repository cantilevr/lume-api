package com.lumeserve.api.platform.error

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FieldsTest {
    @Test
    fun `answers each value built, and throws nothing when every field is valid`() {
        // given
        val fields = Fields()

        // when
        val name = fields.field("name") { "Ana" }
        fields.orThrow()

        // then
        name shouldBe "Ana"
    }

    @Test
    fun `collects every field's refusal, in order, and throws them together`() {
        // given
        val fields = Fields()

        // when
        val name =
            fields.field(
                "name",
            ) { throw InvalidValue("test.name.too_long", mapOf("max" to 80)) }
        fields.field("items[1]") { throw InvalidValue("test.item.unknown") }
        val refused = shouldThrow<Invalid> { fields.orThrow() }

        // then
        name shouldBe null
        refused.errors shouldBe
            listOf(
                FieldError("name", ErrorCode("test.name.too_long"), mapOf("max" to 80)),
                FieldError("items[1]", ErrorCode("test.item.unknown")),
            )
    }
}
