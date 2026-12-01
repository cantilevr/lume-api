package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.security.Permission
import org.springframework.beans.factory.ObjectProvider
import org.springframework.core.ResolvableType
import org.springframework.stereotype.Component
import org.springframework.util.ClassUtils

@Component
class UseCaseRoutes(
    useCases: ObjectProvider<UseCase<*, *>>,
) {
    private val routes: Map<Class<*>, Route> = routesByInputType(useCases.orderedStream().toList())

    val permissions: Set<Permission> = routes.values.map { it.useCase.permission }.toSet()

    fun permissionOf(input: Class<*>): Permission? = routes[input]?.useCase?.permission

    fun routeFor(
        input: Any,
        kind: Class<*>,
    ): Route {
        val route = routes[input.javaClass]
        check(route != null && kind.isInstance(route.useCase)) {
            "No ${kind.simpleName} takes ${input.javaClass.name}"
        }
        return route
    }

    private companion object {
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

class Route(
    val useCase: UseCase<*, *>,
    val resultType: ResolvableType,
) {
    val name: String get() = useCase.permission.key

    @Suppress("UNCHECKED_CAST")
    fun <R> execute(input: Any): R = (useCase as UseCase<Any, R>).execute(input)
}
