package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.command.Command
import com.lumeserve.api.platform.command.Query
import com.lumeserve.api.platform.command.UseCaseRoutes
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

@Component
class ToolRegistry(
    declarations: ObjectProvider<ToolDeclarations>,
    routes: UseCaseRoutes,
    catalogue: PermissionCatalogue,
    private val gate: ProductGate,
) {
    val tools: List<ToolDefinition<*>> =
        declarations
            .orderedStream()
            .toList()
            .flatMap { it.tools }
            .sortedBy { it.name }

    init {
        val shared =
            tools
                .groupingBy { it.name }
                .eachCount()
                .filterValues { it > 1 }
                .keys
                .sorted()
        check(shared.isEmpty()) { "Tools share a name: $shared" }
    }

    private val byName: Map<String, ToolDefinition<*>> = tools.associateBy { it.name }

    private val modules: Map<String, Module> =
        tools.associate { it.name to permissionOf(it, routes, catalogue).module }

    private val products: Set<Module> = modules.values.filter { it.isProduct }.toSet()

    init {
        tools.forEach { tool -> checkName(tool, modules.getValue(tool.name)) }
        tools.forEach(::checkHints)
    }

    fun find(name: String): ToolDefinition<*>? = byName[name]

    fun listFor(account: AccountId): List<ToolDefinition<*>> {
        val productsOn = products.filter { gate.hasProduct(account, it) }.toSet()
        return tools.filter { tool ->
            val module = modules.getValue(tool.name)
            !module.isProduct || module in productsOn
        }
    }

    private companion object {
        val WORDS = Regex("[a-z]+(_[a-z]+)*")

        fun permissionOf(
            tool: ToolDefinition<*>,
            routes: UseCaseRoutes,
            catalogue: PermissionCatalogue,
        ): Permission {
            val permission =
                checkNotNull(routes.permissionOf(tool.sends.java)) {
                    "Tool ${tool.name} sends ${tool.sends.qualifiedName}, which no use case takes"
                }
            check(permission in catalogue.openToAgents) {
                "Tool ${tool.name} sends ${tool.sends.qualifiedName}, whose permission " +
                    "${permission.key} isn't open to agents"
            }
            return permission
        }

        fun checkName(
            tool: ToolDefinition<*>,
            module: Module,
        ) {
            val prefix = module.key.replace('-', '_') + "_"
            check(tool.name.startsWith(prefix) && WORDS.matches(tool.name)) {
                "Tool ${tool.name} must be lowercase words joined by _, starting with $prefix"
            }
        }

        fun checkHints(tool: ToolDefinition<*>) {
            val command = Command::class.java.isAssignableFrom(tool.sends.java)
            val query = Query::class.java.isAssignableFrom(tool.sends.java)
            check(!(tool.hints.readOnly && command)) {
                "Tool ${tool.name} is read-only but sends a command"
            }
            check(tool.hints.readOnly || !query) {
                "Tool ${tool.name} isn't read-only but sends a query"
            }
        }
    }
}
