package com.lumeserve.api.platform.command

import org.springframework.jdbc.support.JdbcTransactionManager
import org.springframework.transaction.TransactionDefinition
import java.sql.Connection
import javax.sql.DataSource

class LumeTransactionManager(
    dataSource: DataSource,
) : JdbcTransactionManager(dataSource) {
    override fun doBegin(
        transaction: Any,
        definition: TransactionDefinition,
    ) {
        val depth = opened.get().size
        var begun = false
        try {
            super.doBegin(transaction, definition)
            begun = true
        } finally {
            if (!begun) opened.get().subList(depth, opened.get().size).clear()
        }
    }

    override fun prepareTransactionalConnection(
        con: Connection,
        definition: TransactionDefinition,
    ) {
        super.prepareTransactionalConnection(con, definition)
        val account = handedOver()
        account.setting?.let { setAccount(con, it) }
        opened.get().add(account)
    }

    override fun doCleanupAfterCompletion(transaction: Any) {
        try {
            super.doCleanupAfterCompletion(transaction)
        } finally {
            opened.get().removeLast()
        }
    }

    private fun handedOver(): TransactionAccount =
        if (AccountHandover.current.isBound) {
            AccountHandover.current.get().take()
        } else {
            TransactionAccount.Unmarked
        }

    private fun setAccount(
        con: Connection,
        setting: String,
    ) {
        con.prepareStatement("select set_config('app.account_id', ?, true)").use {
            it.setString(1, setting)
            it.execute()
        }
    }

    companion object {
        private val opened = ThreadLocal.withInitial { mutableListOf<TransactionAccount>() }

        fun openAccount(): TransactionAccount? = opened.get().lastOrNull()
    }
}
