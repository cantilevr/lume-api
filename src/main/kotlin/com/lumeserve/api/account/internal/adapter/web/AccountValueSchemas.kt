package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.shared.ValueSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class AccountValueSchemas {
    @Bean
    fun accountNameSchema(): ValueSchema = AccountName.schema
}
