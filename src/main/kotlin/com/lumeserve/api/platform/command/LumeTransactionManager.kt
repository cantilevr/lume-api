package com.lumeserve.api.platform.command

import org.springframework.jdbc.support.JdbcTransactionManager
import org.springframework.transaction.TransactionDefinition
import java.sql.Connection
import javax.sql.DataSource

class LumeTransactionManager(
    dataSource: DataSource,
) : JdbcTransactionManager(dataSource) {
    override fun prepareTransactionalConnection(
        con: Connection,
        definition: TransactionDefinition,
    ) {
        super.prepareTransactionalConnection(con, definition)
        if (TransactionAccount.next.isBound) setAccount(con, TransactionAccount.next.get())
    }

    private fun setAccount(
        con: Connection,
        account: TransactionAccount,
    ) {
        con.prepareStatement("select set_config('app.account_id', ?, true)").use {
            it.setString(1, account.setting)
            it.execute()
        }
    }
}
