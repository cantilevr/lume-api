package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import java.lang.reflect.Method
import java.util.UUID

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class InAccountAspect {
    @Around("@annotation(org.springframework.transaction.annotation.Transactional)")
    fun aroundTransaction(call: ProceedingJoinPoint): Any? {
        val account = accountOf(call) ?: return call.proceed()
        return ScopedValue
            .where(TransactionAccount.next, account)
            .call<Any?, Throwable> { call.proceed() }
    }

    private fun accountOf(call: ProceedingJoinPoint): TransactionAccount? {
        val method = (call.signature as MethodSignature).method
        val index = inAccountIndex(method)
        return when {
            method.isAnnotationPresent(OutsideAccount::class.java) -> TransactionAccount.Outside
            index != null -> TransactionAccount.In(accountId(call.args[index]))
            else -> null
        }
    }

    private fun inAccountIndex(method: Method): Int? =
        method.parameterAnnotations
            .indexOfFirst { annotations -> annotations.any { it is InAccount } }
            .takeIf { it >= 0 }

    private fun accountId(argument: Any?): AccountId =
        when (argument) {
            is AccountId -> argument
            is UUID -> AccountId(argument)
            else -> error("an @InAccount parameter must be an AccountId, not $argument")
        }
}
