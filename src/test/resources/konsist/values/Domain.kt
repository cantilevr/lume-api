package com.lumeserve.api.account.internal.core.domain

class AccountName(
    val value: String,
)

class Account(
    val id: AccountId,
    val name: AccountName,
)

class Counter(
    var count: Int,
)

class NameTaken(
    val name: AccountName,
) : Refusal()

abstract class Named(
    val name: String,
)

sealed class Outcome(
    val code: String,
)

annotation class Marker(
    val reason: String,
)

class Plain(
    raw: String,
)
