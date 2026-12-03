package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.platform.web.ValueSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class AccountValueSchemas {
    @Bean
    fun accountNameSchema(): ValueSchema =
        ValueSchema("account.name", minLength = 1, maxLength = AccountName.MAX)

    @Bean
    fun productSchema(): ValueSchema = ValueSchema("account.product", values = Products.keys)
}
