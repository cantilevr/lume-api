package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.shared.ValueSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class IdentityValueSchemas {
    @Bean
    fun personNameSchema(): ValueSchema = PersonName.schema
}
