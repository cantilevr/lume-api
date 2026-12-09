package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.platform.web.ValueSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class IdentityValueSchemas {
    @Bean
    fun personNameSchema(): ValueSchema.Text =
        ValueSchema.Text("identity.person.name", minLength = 1, maxLength = PersonName.MAX)
}
