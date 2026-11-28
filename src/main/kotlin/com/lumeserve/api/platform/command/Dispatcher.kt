package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.ProductGate
import org.springframework.beans.factory.ObjectProvider
import org.springframework.core.ResolvableType
import org.springframework.stereotype.Component
import org.springframework.util.ClassUtils

@Component
class Dispatcher(
    useCases: ObjectProvider<UseCase<*, *>>,
    private val permissionGate: PermissionGate,
    private val productGate: ProductGate,
) {
    private val byType: Map<Class<*>, UseCase<*, *>> =
        mapByInputType(useCases.orderedStream().toList())

    val permissions: Set<Permission> = byType.values.map { it.permission }.toSet()

    fun <R> send(command: Command<R>): R = run(command, CommandUseCase::class.java)

    fun <R> ask(query: Query<R>): R = run(query, QueryUseCase::class.java)

    fun permissionOf(input: Class<*>): Permission? = byType[input]?.permission

    private fun <R> run(
        input: Any,
        kind: Class<*>,
    ): R {
        val useCase = useCaseFor(input, kind)
        admit(useCase.permission, input)
        @Suppress("UNCHECKED_CAST")
        return (useCase as UseCase<Any, R>).execute(input)
    }

    private fun useCaseFor(
        input: Any,
        kind: Class<*>,
    ): UseCase<*, *> {
        val useCase = byType[input.javaClass]
        check(useCase != null && kind.isInstance(useCase)) {
            "No ${kind.simpleName} takes ${input.javaClass.name}"
        }
        return useCase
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

    private companion object {
        fun mapByInputType(useCases: List<UseCase<*, *>>): Map<Class<*>, UseCase<*, *>> {
            val byType = useCases.groupBy(::inputTypeOf)
            val shared = byType.filterValues { it.size > 1 }
            check(shared.isEmpty()) {
                shared.entries.joinToString("; ") { (type, cases) ->
                    "${type.name} is taken by ${cases.joinToString {
                        ClassUtils
                            .getUserClass(
                                it,
                            ).name
                    }}"
                }
            }
            return byType.mapValues { it.value.single() }
        }

        fun inputTypeOf(useCase: UseCase<*, *>): Class<*> {
            val type = ClassUtils.getUserClass(useCase)
            val asCommand = ResolvableType.forClass(type).`as`(CommandUseCase::class.java)
            val asQuery = ResolvableType.forClass(type).`as`(QueryUseCase::class.java)
            check((asCommand == ResolvableType.NONE) != (asQuery == ResolvableType.NONE)) {
                "${type.name} must implement exactly one of CommandUseCase or QueryUseCase"
            }
            val input =
                (
                    if (asCommand !=
                        ResolvableType.NONE
                    ) {
                        asCommand
                    } else {
                        asQuery
                    }
                ).getGeneric(0).resolve()
            return checkNotNull(input) { "${type.name} doesn't name the type it takes" }
        }
    }
}
