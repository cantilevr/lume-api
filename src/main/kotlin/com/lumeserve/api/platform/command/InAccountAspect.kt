package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.core.Ordered
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.lang.reflect.Method
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.jvm.kotlinFunction

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class InAccountAspect {
    private val inAccountIndexes = ConcurrentHashMap<Method, Int>()

    @Around("@annotation(org.springframework.transaction.annotation.Transactional)")
    fun aroundTransaction(call: ProceedingJoinPoint): Any? {
        val method = (call.signature as MethodSignature).method
        val account = accountOf(method, call.args)
        refuseJoiningAnotherAccount(method, account)
        return ScopedValue
            .where(AccountHandover.current, AccountHandover(account))
            .call<Any?, Throwable> { call.proceed() }
    }

    private fun accountOf(
        method: Method,
        args: Array<Any?>,
    ): TransactionAccount {
        val index = inAccountIndex(method)
        return when {
            method.isAnnotationPresent(OutsideAccount::class.java) -> TransactionAccount.Outside
            method.isAnnotationPresent(EveryAccount::class.java) -> TransactionAccount.Every
            index != null -> TransactionAccount.In(accountId(args[index]))
            else -> TransactionAccount.Unmarked
        }
    }

    private fun refuseJoiningAnotherAccount(
        method: Method,
        account: TransactionAccount,
    ) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) return
        val open = LumeTransactionManager.openAccount() ?: return
        check(!joins(method) || account.canJoin(open)) {
            "$method asks for $account but would join a transaction in $open"
        }
    }

    private fun TransactionAccount.canJoin(open: TransactionAccount): Boolean =
        when (this) {
            TransactionAccount.Every, is TransactionAccount.In -> this == open

            TransactionAccount.Unmarked,
            TransactionAccount.Outside,
            -> open != TransactionAccount.Every
        }

    private fun joins(method: Method): Boolean {
        val propagation =
            AnnotatedElementUtils
                .findMergedAnnotation(method, Transactional::class.java)
                ?.propagation
        return propagation !in nonJoining
    }

    private fun inAccountIndex(method: Method): Int? =
        inAccountIndexes.computeIfAbsent(method, ::findInAccountIndex).takeIf { it >= 0 }

    private fun findInAccountIndex(method: Method): Int {
        val index =
            method.parameterAnnotations.indexOfFirst { annotations ->
                annotations.any { it is InAccount }
            }
        if (index >= 0) requireAccountId(method, index)
        return index
    }

    private fun requireAccountId(
        method: Method,
        index: Int,
    ) {
        val type =
            method.kotlinFunction
                ?.parameters
                ?.drop(1)
                ?.getOrNull(index)
                ?.type
        check(type?.classifier == AccountId::class && !type.isMarkedNullable) {
            "$method marks a parameter @InAccount that isn't a non-null AccountId"
        }
    }

    private fun accountId(argument: Any?): AccountId =
        when (argument) {
            is AccountId -> argument
            is UUID -> AccountId(argument)
            else -> error("unreachable: requireAccountId lets only a non-null AccountId through")
        }

    private companion object {
        val nonJoining =
            setOf(Propagation.REQUIRES_NEW, Propagation.NOT_SUPPORTED, Propagation.NEVER)
    }
}
