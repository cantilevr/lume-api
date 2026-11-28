package com.lumeserve.api.platform.command

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import javax.sql.DataSource

@Configuration
class TransactionConfig {
    @Bean
    fun transactionManager(dataSource: DataSource) = LumeTransactionManager(dataSource)
}
