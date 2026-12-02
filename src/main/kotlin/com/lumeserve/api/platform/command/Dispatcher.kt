package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import com.lumeserve.api.platform.observability.UseCaseObservations
import com.lumeserve.api.platform.security.CurrentCall
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Clock

@Component
class Dispatcher(
    private val routes: UseCaseRoutes,
    private val admission: Admission,
    private val claims: CommandClaims,
    private val observations: UseCaseObservations,
    private val clock: Clock,
) {
    fun <R> send(command: Command<R>): R {
        check(
            RunningCommand.current() == null &&
                !TransactionSynchronizationManager.isActualTransactionActive(),
        ) {
            "${command.javaClass.name} was sent from inside a running command or an open transaction"
        }
        val route = routes.routeFor(command, CommandUseCase::class.java)
        val account = (command as? ForAccount)?.account
        return observations.around(route.name, account) {
            admission.admit(route.useCase.permission, command)
            if (account == null) {
                runAs(unclaimed(route), route, command)
            } else {
                claims.run(route, command, account) { running -> runAs(running, route, command) }
            }
        }
    }

    fun <R> ask(query: Query<R>): R {
        val route = routes.routeFor(query, QueryUseCase::class.java)
        return observations.around(route.name, (query as? ForAccount)?.account) {
            admission.admit(route.useCase.permission, query)
            route.execute(query)
        }
    }

    private fun unclaimed(route: Route): RunningCommand =
        RunningCommand(LogEntry.of(unclaimedId(), route.name, clock), run = null)

    private fun unclaimedId(): CommandId {
        val call = CurrentCall.get()
        val sentByListener = call.causedBy != null
        return call.commandId?.takeIf { sentByListener } ?: CommandId.new(clock)
    }

    private fun <R> runAs(
        running: RunningCommand,
        route: Route,
        command: Command<R>,
    ): R {
        LogContext.put(LogField.COMMAND_ID, running.id)
        return CurrentCall.get().copy(commandId = running.id).around {
            running.around { route.execute<R>(command) }
        }
    }
}
