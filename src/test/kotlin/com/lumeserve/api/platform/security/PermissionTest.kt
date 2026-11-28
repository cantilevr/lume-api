package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class PermissionTest {
    @Test
    fun `a permission's key is its module, resource and verb`() {
        // given
        val permission = Permission(Module.RESTAURANT_APPS, "products", "turn-on")

        // when
        val key = permission.key

        // then
        key shouldBe "restaurant-apps:products:turn-on"
    }

    @ParameterizedTest
    @ValueSource(strings = ["Wines", "wines:add", "wines_add", "", "-add", "add-"])
    fun `a resource or verb that isn't lowercase words is refused`(word: String) {
        // given
        val module = Module.CELLAR

        // when
        val asResource = shouldThrow<IllegalArgumentException> { Permission(module, word, "add") }
        val asVerb = shouldThrow<IllegalArgumentException> { Permission(module, "wines", word) }

        // then
        asResource.message shouldBe
            "A permission is <module>:<resource>:<verb> in lowercase: $word:add"
        asVerb.message shouldBe
            "A permission is <module>:<resource>:<verb> in lowercase: wines:$word"
    }
}
