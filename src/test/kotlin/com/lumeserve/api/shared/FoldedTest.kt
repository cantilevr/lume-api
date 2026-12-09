package com.lumeserve.api.shared

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FoldedTest {
    @Test
    fun `drops case and accents`() {
        // when
        val folded = "Touriga Nacional, Baga, Alvarinho, Castelão, Açores".folded()

        // then
        folded shouldBe "touriga nacional, baga, alvarinho, castelao, acores"
    }

    @Test
    fun `folds a letter and its accent written apart as one written whole`() {
        // when
        val apart = "Castelão".folded()
        val whole = "Castelão".folded()

        // then
        apart shouldBe whole
    }
}
