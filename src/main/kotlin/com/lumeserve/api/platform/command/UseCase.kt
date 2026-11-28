package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.AccountId

interface Command<R>

interface Query<R>

interface ForAccount {
    val account: AccountId
}

interface UseCase<I, R> {
    val permission: Permission

    fun execute(input: I): R
}

interface CommandUseCase<C : Command<R>, R> : UseCase<C, R>

interface QueryUseCase<Q : Query<R>, R> : UseCase<Q, R>
