package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.web.Change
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

    @Test
    fun `puts a refusal of a part of the value below its field`() {
        // given
        val fields = Fields()

        // when
        fields.field(
            "name",
        ) { throw InvalidValue("test.name.too_long", mapOf("max" to 80), at = "pt") }
        val refused = shouldThrow<Invalid> { fields.orThrow() }

        // then
        refused.errors shouldBe
            listOf(FieldError("name.pt", ErrorCode("test.name.too_long"), mapOf("max" to 80)))
    }

    @Test
    fun `keeps a field left out, without building it`() {
        // given
        val fields = Fields()

        // when
        val change = fields.change("language", Change.Keep) { error("built") }
        fields.orThrow()

        // then
        change shouldBe Change.Keep
    }

    @Test
    fun `builds a value that is set`() {
        // given
        val fields = Fields()

        // when
        val change = fields.change("language", Change.Set("en")) { it?.uppercase() }
        fields.orThrow()

        // then
        change shouldBe Change.Set("EN")
    }

    @Test
    fun `clears a field whose value type takes none`() {
        // given
        val fields = Fields()

        // when
        val change = fields.change("nickname", Change.Clear) { it }
        fields.orThrow()

        // then
        change shouldBe Change.Clear
    }

    @Test
    fun `refuses to clear a field whose value type needs a value`() {
        // given
        val fields = Fields()

        // when
        val change =
            fields.change("language", Change.Clear) {
                it
                    ?: throw InvalidValue("language.required")
            }
        val refused = shouldThrow<Invalid> { fields.orThrow() }

        // then
        change shouldBe null
        refused.errors shouldBe listOf(FieldError("language", ErrorCode("language.required")))
    }

    @Test
    fun `refuses a value set that its value type refuses`() {
        // given
        val fields = Fields()

        // when
        fields.change("language", Change.Set("fr")) { throw InvalidValue("language.invalid") }
        val refused = shouldThrow<Invalid> { fields.orThrow() }

        // then
        refused.errors shouldBe listOf(FieldError("language", ErrorCode("language.invalid")))
    }
}
