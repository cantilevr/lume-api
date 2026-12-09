package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import java.util.Base64
import java.util.UUID

class CursorTest {
    private val id = UUID.randomUUID()
    private val filters = mapOf("region" to "douro")

    @Test
    fun `reads back the sort values and id it was made from`() {
        // given
        val cursor = Cursor.encode("name", filters, listOf("Casa Ávila"), id)

        // when
        val position = cursor.decode("name", filters, sortValues = 1)

        // then
        position shouldBe Cursor.Position(listOf("Casa Ávila"), id)
    }

    @Test
    fun `reads back an empty sort value as empty`() {
        // given
        val cursor = Cursor.encode("producer", filters, listOf("Casa Ávila", null), id)

        // when
        val position = cursor.decode("producer", filters, sortValues = 2)

        // then
        position shouldBe Cursor.Position(listOf("Casa Ávila", null), id)
    }

    @Test
    fun `is safe in a URL`() {
        // when
        val cursor = Cursor.encode("name", filters, listOf("a/b+c?d=e&f"), id)

        // then
        cursor.value shouldNotContain Regex("[^A-Za-z0-9_-]")
    }

    @Test
    fun `refuses a cursor from another sort`() {
        // given
        val cursor = Cursor.encode("added", filters, listOf("x"), id)

        // when / then
        shouldRefuse { cursor.decode("name", filters, sortValues = 1) }
    }

    @Test
    fun `refuses a cursor from other filters`() {
        // given
        val cursor = Cursor.encode("name", mapOf("region" to "dão"), listOf("x"), id)

        // when / then
        shouldRefuse { cursor.decode("name", filters, sortValues = 1) }
    }

    @Test
    fun `refuses a cursor with another number of sort values`() {
        // given
        val cursor = Cursor.encode("name", filters, listOf("x", "y"), id)

        // when / then
        shouldRefuse { cursor.decode("name", filters, sortValues = 1) }
    }

    @Test
    fun `refuses a damaged cursor`() {
        // given
        val notBase64 = Cursor("not base64!")
        val notJson = Cursor(Base64.getUrlEncoder().encodeToString("plain".toByteArray()))
        val wrongShape = Cursor(Base64.getUrlEncoder().encodeToString("""{"a":1}""".toByteArray()))

        // when / then
        listOf(notBase64, notJson, wrongShape).forEach { cursor ->
            shouldRefuse { cursor.decode("name", filters, sortValues = 1) }
        }
    }

    private fun shouldRefuse(decode: () -> Unit) {
        val refused = shouldThrow<Invalid>(decode)
        refused.errors shouldBe listOf(FieldError("after", ErrorCode("paging.cursor.invalid")))
    }
}
