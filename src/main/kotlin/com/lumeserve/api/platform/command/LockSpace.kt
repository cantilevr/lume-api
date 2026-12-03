package com.lumeserve.api.platform.command

enum class LockSpace(
    val number: Int,
) {
    INVITE_EMAIL(1),
}

interface TransactionLocks {
    fun lock(
        space: LockSpace,
        key: String,
    )
}
