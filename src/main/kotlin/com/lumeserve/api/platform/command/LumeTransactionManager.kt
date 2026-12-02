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
        account.setting?.let { set(con, "app.account_id", it) }
        if (account.admin) set(con, "app.admin", "on")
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

    private fun set(
        con: Connection,
        name: String,
        value: String,
    ) {
        con.prepareStatement("select set_config(?, ?, true)").use {
            it.setString(1, name)
            it.setString(2, value)
            it.execute()
        }
    }

    companion object {
        private val opened = ThreadLocal.withInitial { mutableListOf<TransactionAccount>() }

        fun openAccount(): TransactionAccount? = opened.get().lastOrNull()
    }
}
