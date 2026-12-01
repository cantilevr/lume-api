package com.lumeserve.api.platform.command

import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import javax.sql.DataSource

@Configuration
class TransactionConfig {
    @Bean
    fun transactionManager(
        dataSource: DataSource,
        log: ObjectProvider<CommandLog>,
        clock: ObjectProvider<Clock>,
    ) = LumeTransactionManager(dataSource, log, clock.getObject())
}
