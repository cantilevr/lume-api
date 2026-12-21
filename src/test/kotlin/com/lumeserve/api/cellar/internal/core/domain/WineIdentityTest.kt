package com.lumeserve.api.cellar.internal.core.domain

import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class WineIdentityTest {
    private fun identity(
        producer: String?,
        vintage: Int?,
        vararg names: String,
    ) = WineIdentity.of(
        WineFacts(producer = Producer.of(producer), vintage = vintage?.let(Vintage::stored)),
        names.toList(),
    )

    private fun of(
        producer: String?,
        vintage: Int?,
        vararg names: String,
    ) = identity(producer, vintage, *names).shouldNotBeNull()

    @Nested
    inner class Of {
        @Test
        fun `a wine with no producer has none`() {
            identity(null, 2019, "Reserva").shouldBeNull()
        }

        @Test
        fun `a wine with no name has none`() {
            identity("Quinta do Crasto", 2019).shouldBeNull()
        }
    }

    @Nested
    inner class SameAs {
        @Test
        fun `two wines with the same producer, vintage and name are the same`() {
            of("Quinta do Crasto", 2019, "Reserva")
                .sameAs(of("Quinta do Crasto", 2019, "Reserva"))
                .shouldBeTrue()
        }

        @Test
        fun `ignores case and accents in the producer and the names`() {
            of("Quinta do Côtto", 2019, "Grande Escolha")
                .sameAs(of("QUINTA DO COTTO", 2019, "grande escólha"))
                .shouldBeTrue()
        }

        @Test
        fun `a name shared in any language is enough`() {
            of("Quinta do Crasto", 2019, "Vinha Maria Teresa", "Reserva")
                .sameAs(of("Quinta do Crasto", 2019, "Reserva", "Old Vines"))
                .shouldBeTrue()
        }

        @Test
        fun `two wines without a vintage are the same`() {
            of("Ramos Pinto", null, "Tawny 10 Anos")
                .sameAs(of("Ramos Pinto", null, "Tawny 10 Anos"))
                .shouldBeTrue()
        }

        @Test
        fun `another vintage is another wine`() {
            of(
                "Quinta do Crasto",
                2019,
                "Reserva",
            ).sameAs(of("Quinta do Crasto", 2020, "Reserva")).shouldBeFalse()
            of(
                "Quinta do Crasto",
                2019,
                "Reserva",
            ).sameAs(of("Quinta do Crasto", null, "Reserva")).shouldBeFalse()
        }

        @Test
        fun `another producer is another wine`() {
            of(
                "Quinta do Crasto",
                2019,
                "Reserva",
            ).sameAs(of("Quinta do Vallado", 2019, "Reserva")).shouldBeFalse()
        }

        @Test
        fun `no shared name is another wine`() {
            of("Quinta do Crasto", 2019, "Reserva", "Reserve")
                .sameAs(of("Quinta do Crasto", 2019, "Vinha da Ponte"))
                .shouldBeFalse()
        }
    }
}
