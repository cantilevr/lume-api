package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.Malformed
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import com.lumeserve.api.platform.observability.UseCaseObservations
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.shared.AccountId
import org.springframework.beans.factory.ObjectProvider
import org.springframework.core.ResolvableType
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.util.ClassUtils
import java.time.Clock
import java.time.Duration

@Component
@Suppress("LongParameterList")
class Dispatcher(
    useCases: ObjectProvider<UseCase<*, *>>,
    private val permissionGate: PermissionGate,
    private val productGate: ProductGate,
    private val log: CommandLog,
    private val json: CommandJson,
    private val clock: Clock,
    private val observations: UseCaseObservations,
) {
    private val routes: Map<Class<*>, Route> = routesByInputType(useCases.orderedStream().toList())

    val permissions: Set<Permission> = routes.values.map { it.useCase.permission }.toSet()

    fun <R> send(command: Command<R>): R {
        check(
            RunningCommand.current() == null &&
                !TransactionSynchronizationManager.isActualTransactionActive(),
        ) {
            "${command.javaClass.name} was sent from inside a running command or an open transaction"
        }
        val route = routeFor(command, CommandUseCase::class.java)
        val account = (command as? ForAccount)?.account
        return observations.around(route.name, account) {
            admit(route.useCase.permission, command)
            if (account == null) {
                runUnclaimed(route, command)
            } else {
                runClaimed(route, command, account)
            }
        }
    }

    fun <R> ask(query: Query<R>): R {
        val route = routeFor(query, QueryUseCase::class.java)
        return observations.around(route.name, (query as? ForAccount)?.account) {
            admit(route.useCase.permission, query)
            execute(route, query)
        }
    }

    fun permissionOf(input: Class<*>): Permission? = routes[input]?.useCase?.permission

    private fun <R> runUnclaimed(
        route: Route,
        command: Command<R>,
    ): R =
        runAs(
            RunningCommand(LogEntry.of(CommandId.new(clock), route.name, clock), run = null),
            route,
            command,
        )

    @Suppress("ThrowsCount")
    private fun <R> runClaimed(
        route: Route,
        command: Command<R>,
        account: AccountId,
    ): R {
        val entry = LogEntry.of(commandId(), route.name, clock)
        return when (val claim = log.claim(account, entry, json.hash(route.name, command))) {
            is Claim.New -> {
                runAndFinish(route, command, account, RunningCommand(entry, claim.run))
            }

            Claim.Running -> {
                throw Conflict(PlatformErrors.COMMAND_IN_PROGRESS, retryAfter = RETRY)
            }

            Claim.Written -> {
                throw Conflict(PlatformErrors.COMMAND_ALREADY_DONE)
            }

            Claim.Reused -> {
                throw Refused(PlatformErrors.COMMAND_ID_REUSED)
            }

            is Claim.Done -> {
                @Suppress("UNCHECKED_CAST")
                json.replay(claim.answer, route.resultType) as R
            }
        }
    }

    private fun <R> runAndFinish(
        route: Route,
        command: Command<R>,
        account: AccountId,
        running: RunningCommand,
    ): R {
        val run = checkNotNull(running.run)
        val result =
            try {
                runAs(running, route, command)
            } catch (busy: TryLater) {
                throw busy
            } catch (refusal: Refusal) {
                log.finish(account, running.id, run, json.refusal(refusal))
                throw refusal
            }
        log.finish(account, running.id, run, json.result(result))
        return result
    }

    private fun <R> runAs(
        running: RunningCommand,
        route: Route,
        command: Command<R>,
    ): R {
        LogContext.put(LogField.COMMAND_ID, running.id)
        return CurrentCall.get().copy(commandId = running.id).around {
            running.around { execute<R>(route, command) }
        }
    }

    private fun commandId(): CommandId {
        val call = CurrentCall.get()
        return call.commandId
            ?: if (call.actor == SystemActor) {
                CommandId.new(clock)
            } else {
                throw Malformed(PlatformErrors.IDEMPOTENCY_KEY_MISSING)
            }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <R> execute(
        route: Route,
        input: Any,
    ): R = (route.useCase as UseCase<Any, R>).execute(input)

    private fun routeFor(
        input: Any,
        kind: Class<*>,
    ): Route {
        val route = routes[input.javaClass]
        check(route != null && kind.isInstance(route.useCase)) {
            "No ${kind.simpleName} takes ${input.javaClass.name}"
        }
        return route
    }

    private fun admit(
        permission: Permission,
        input: Any,
    ) {
        val actor = CurrentCall.get().actor
        val account = (input as? ForAccount)?.account
        if (!permissionGate.allows(actor, account, permission)) {
            throw NotAllowed(PlatformErrors.ACCESS_DENIED)
        }
        if (permission.module.isProduct &&
            (account == null || !productGate.hasProduct(account, permission.module))
        ) {
            throw NotAllowed(PlatformErrors.PRODUCT_OFF)
        }
    }

    private class Route(
        val useCase: UseCase<*, *>,
        val resultType: ResolvableType,
    ) {
        val name: String get() = useCase.permission.key
    }

    private companion object {
        val RETRY: Duration = Duration.ofSeconds(1)

        fun routesByInputType(useCases: List<UseCase<*, *>>): Map<Class<*>, Route> {
            val typed = useCases.map(::typesOf)
            val shared = typed.groupBy { it.first }.filterValues { it.size > 1 }
            check(shared.isEmpty()) {
                shared.entries.joinToString("; ") { (type, cases) ->
                    "${type.name} is taken by " +
                        cases.joinToString { ClassUtils.getUserClass(it.second.useCase).name }
                }
            }
            return typed.toMap()
        }

        fun typesOf(useCase: UseCase<*, *>): Pair<Class<*>, Route> {
            val type = ClassUtils.getUserClass(useCase)
            val asCommand = ResolvableType.forClass(type).`as`(CommandUseCase::class.java)
            val asQuery = ResolvableType.forClass(type).`as`(QueryUseCase::class.java)
            check((asCommand == ResolvableType.NONE) != (asQuery == ResolvableType.NONE)) {
                "${type.name} must implement exactly one of CommandUseCase or QueryUseCase"
            }
            val declared = if (asCommand != ResolvableType.NONE) asCommand else asQuery
            val input =
                checkNotNull(declared.getGeneric(0).resolve()) {
                    "${type.name} doesn't name the type it takes"
                }
            return input to Route(useCase, declared.getGeneric(1))
        }
    }
}
