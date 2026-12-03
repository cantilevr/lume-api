package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PageRequestTest {
    @Test
    fun `asks for 50 from the first page when nothing is sent`() {
        // when
        val request = PageRequest.of(after = null, limit = null)

        // then
        request shouldBe PageRequest(after = null, limit = 50, count = false)
    }

    @Test
    fun `reads an empty after as the first page`() {
        // when
        val request = PageRequest.of(after = "", limit = 10)

        // then
        request.after.shouldBeNull()
        request.limit shouldBe 10
    }

    @Test
    fun `keeps the cursor it's sent`() {
        // when
        val request = PageRequest.of(after = "abc", limit = 200)

        // then
        request.after shouldBe Cursor("abc")
    }

    @Test
    fun `refuses a limit outside 1 to 200 on limit`() {
        // when
        val tooMany = shouldThrow<Invalid> { PageRequest.of(after = null, limit = 201) }
        val none = shouldThrow<Invalid> { PageRequest.of(after = null, limit = 0) }

        // then
        val error =
            FieldError("limit", ErrorCode("paging.limit.invalid"), mapOf("min" to 1, "max" to 200))
        tooMany.errors shouldBe listOf(error)
        none.errors shouldBe listOf(error)
    }
}
