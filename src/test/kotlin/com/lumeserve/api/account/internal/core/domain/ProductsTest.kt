package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ProductsTest {
    @Test
    fun `reads a product's key`() {
        // when
        val product = Products.of("restaurant-apps")

        // then
        product shouldBe Module.RESTAURANT_APPS
    }

    @Test
    fun `refuses a key that isn't a product's, naming it`() {
        // when
        val unknown = shouldThrow<InvalidValue> { Products.of("billing") }
        val notProduct = shouldThrow<InvalidValue> { Products.of("identity") }

        // then
        unknown.code shouldBe "account.product.invalid"
        unknown.params shouldBe mapOf("product" to "billing")
        notProduct.code shouldBe "account.product.invalid"
    }

    @Test
    fun `its schema lists every product's key, in Module's order, and no other module's`() {
        // then
        Products.schema.values.orEmpty() shouldContainExactly
            Module.entries.filter { it.isProduct }.map { it.key }
    }
}
