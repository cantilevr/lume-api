package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.shared.AccountId
import org.springframework.beans.factory.ObjectProvider
import org.springframework.jdbc.support.JdbcTransactionManager
import org.springframework.transaction.TransactionDefinition
import java.sql.Connection
import java.time.Clock
import javax.sql.DataSource

class LumeTransactionManager(
    dataSource: DataSource,
    private val log: ObjectProvider<CommandLog>,
    private val clock: Clock,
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
        account.setting?.let { setting(con, "app.account_id", it) }
        opened.get().add(account)
        val command = RunningCommand.current()
        if (account is TransactionAccount.In && command != null && !definition.isReadOnly) {
            setting(con, "app.command_id", command.id.value.toString())
            log.getObject().log(con, entryFor(command, account.account))
        }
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

    private fun setting(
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

    private fun entryFor(
        command: RunningCommand,
        account: AccountId,
    ): LogEntry {
        val call = CurrentCall.get()
        val actor = call.causedBy ?: call.actor
        return LogEntry(
            id = command.id,
            account = account,
            name = command.name,
            actorKind = kindOf(actor),
            person = (actor as? PersonActor)?.person,
            occurredAt = call.occurredAt,
            receivedAt = clock.instant(),
            claimed = command.claimed,
        )
    }

    private fun kindOf(actor: Actor): String =
        when (actor) {
            AnonymousActor -> "anonymous"
            is PersonActor -> "person"
            AdminActor -> "admin"
            SystemActor -> "system"
        }

    companion object {
        private val opened = ThreadLocal.withInitial { mutableListOf<TransactionAccount>() }

        fun openAccount(): TransactionAccount? = opened.get().lastOrNull()
    }
}
