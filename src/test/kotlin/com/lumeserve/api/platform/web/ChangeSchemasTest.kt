package com.lumeserve.api.platform.web

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverters
import org.junit.jupiter.api.Test

class ChangeSchemasTest {
    private val models =
        ModelConverters(true)
            .apply { addConverter(ChangeSchemas()) }
            .readAll(AnnotatedType(Patch::class.java))

    private val patch = checkNotNull(models["Patch"])

    @Test
    fun `a change is optional`() {
        patch.required.shouldBeNull()
    }

    @Test
    fun `a change that can't be cleared is its value's schema, not nullable`() {
        patch.properties.getValue("name").types shouldBe setOf("string")
    }

    @Test
    fun `a change that can be cleared is its value's schema or null`() {
        patch.properties
            .getValue("nickname")
            .oneOf
            .map { it.types } shouldContainExactly listOf(setOf("string"), setOf("null"))
    }

    data class Patch(
        val name: Change<String>,
        val nickname: Change<String?>,
    )
}
