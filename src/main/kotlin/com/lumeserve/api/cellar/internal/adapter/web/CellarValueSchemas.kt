package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Grape
import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.web.ValueRules
import com.lumeserve.api.platform.web.ValueSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class CellarValueSchemas {
    @Bean
    fun producerSchema(): ValueSchema.Text =
        ValueSchema.Text("cellar.producer", maxLength = Producer.MAX)

    @Bean
    fun regionSchema(): ValueSchema.Text = ValueSchema.Text("cellar.region", maxLength = Region.MAX)

    @Bean
    fun grapeSchema(): ValueSchema.Text =
        ValueSchema.Text("cellar.grape", minLength = 1, maxLength = Grape.MAX)

    @Bean
    fun grapesSchema(): ValueSchema.ListOf =
        ValueSchema.ListOf("cellar.grapes", items = "cellar.grape", maxItems = Grapes.MAX)

    @Bean
    fun vintageSchema(): ValueSchema.Number =
        ValueSchema.Number(
            "cellar.vintage",
            minimum = Vintage.MIN.toLong(),
            codes = mapOf(ValueRules.TOO_SMALL to CellarErrors.VINTAGE_INVALID),
        )

    @Bean
    fun alcoholSchema(): ValueSchema.Number =
        ValueSchema.Number(
            "cellar.alcohol",
            minimum = Alcohol.MIN.toLong(),
            maximum = Alcohol.MAX.toLong(),
            codes =
                mapOf(
                    ValueRules.TOO_SMALL to CellarErrors.ALCOHOL_INVALID,
                    ValueRules.TOO_LARGE to CellarErrors.ALCOHOL_INVALID,
                ),
        )
}
