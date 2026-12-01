package com.lumeserve.api.platform.command

import org.jooq.DSLContext
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronizationManager

@Component
class JooqTransactionLocks(
    private val db: DSLContext,
) : TransactionLocks {
    override fun lock(
        space: LockSpace,
        key: String,
    ) {
        check(TransactionSynchronizationManager.isActualTransactionActive()) {
            "A $space lock is held until its transaction ends, so it needs one"
        }
        db.execute("select pg_advisory_xact_lock(?, hashtext(?))", space.number, key)
    }
}
