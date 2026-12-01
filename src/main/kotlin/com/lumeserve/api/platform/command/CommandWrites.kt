package com.lumeserve.api.platform.command

import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.annotation.Before
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.transaction.interceptor.TransactionAspectSupport

@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
class CommandWrites(
    private val log: CommandLog,
) {
    @Before("@annotation(org.springframework.transaction.annotation.Transactional)")
    fun markWritten() {
        val command = RunningCommand.current() ?: return
        val status = TransactionAspectSupport.currentTransactionStatus()
        val account = LumeTransactionManager.openAccount() as? TransactionAccount.In
        if (status.isNewTransaction && !status.isReadOnly && account != null) {
            log.written(account.account, command)
        }
    }
}
