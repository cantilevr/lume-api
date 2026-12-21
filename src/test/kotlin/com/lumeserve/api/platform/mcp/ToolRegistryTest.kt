package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.UseCase
import com.lumeserve.api.platform.command.UseCaseRoutes
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestOutsideCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestOutsideUseCase
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestProductCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestProductQuery
import com.lumeserve.api.platform.testing.fixtures.module.TestProductQueryUseCase
import com.lumeserve.api.platform.testing.fixtures.module.TestProductUseCase
import com.lumeserve.api.platform.testing.fixtures.module.TestQuery
import com.lumeserve.api.platform.testing.fixtures.module.TestQueryUseCase
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.support.StaticListableBeanFactory
import java.util.UUID
import kotlin.reflect.KClass
import kotlin.reflect.typeOf

class ToolRegistryTest {
    private val account = AccountId(UUID.randomUUID())
    private val productsOn = mutableSetOf<Module>()
    private val asked = mutableListOf<Module>()
    private val gate =
        object : ProductGate {
            override fun hasProduct(
                account: AccountId,
                product: Module,
            ): Boolean {
                asked += product
                return product in productsOn
            }
        }

    @Nested
    inner class `Starting up` {
        @Test
        fun `takes tools that follow every rule`() {
            // when
            val registry =
                registryOf(
                    tool("account_add_widget"),
                    tool("account_read_widget", TestQuery::class, true),
                )

            // then
            registry.tools.map { it.name } shouldContainExactly
                listOf("account_add_widget", "account_read_widget")
        }

        @Test
        fun `refuses two tools that share a name`() {
            // when
            val refused =
                shouldThrow<IllegalStateException> {
                    registryOf(tool("account_add_widget"), tool("account_add_widget"))
                }

            // then
            refused.message shouldContain "Tools share a name: [account_add_widget]"
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "add_widget", "cellar_add_widget", "account_Add_widget", "account-add-widget",
                "account__add", "account_", "account_add2",
            ],
        )
        fun `refuses a name that isn't lowercase words joined by _ after its module's key`(
            name: String,
        ) {
            // when
            val refused = shouldThrow<IllegalStateException> { registryOf(tool(name)) }

            // then
            refused.message shouldContain
                "Tool $name must be lowercase words joined by _, starting with account_"
        }

        @Test
        fun `turns a hyphen in the module's key into _`() {
            // given
            val apps = TestPermissions.WIDGETS_ADD.copy(module = Module.RESTAURANT_APPS)

            // when
            val registry =
                registryOf(
                    tool("restaurant_apps_add_widget"),
                    routes = routesOf(useCaseOf(apps)),
                    open = setOf(apps),
                )

            // then
            registry.find("restaurant_apps_add_widget")?.name shouldBe "restaurant_apps_add_widget"
        }

        @Test
        fun `refuses a tool whose command or query no use case takes`() {
            // when
            val refused =
                shouldThrow<IllegalStateException> {
                    registryOf(tool("account_add_widget"), routes = routesOf(TestQueryUseCase()))
                }

            // then
            refused.message shouldContain
                "Tool account_add_widget sends ${TestCommand::class.qualifiedName}, which no use case takes"
        }

        @Test
        fun `refuses a tool whose use case's permission isn't open to agents`() {
            // when
            val refused =
                shouldThrow<IllegalStateException> {
                    registryOf(tool("account_count_widgets", TestOutsideCommand::class))
                }

            // then
            refused.message shouldContain
                "whose permission account:widgets:count-all isn't open to agents"
        }

        @Test
        fun `refuses a read-only tool that sends a command`() {
            // when
            val refused =
                shouldThrow<IllegalStateException> {
                    registryOf(tool("account_add_widget", TestCommand::class, readOnly = true))
                }

            // then
            refused.message shouldContain "Tool account_add_widget is read-only but sends a command"
        }

        @Test
        fun `refuses a tool that isn't read-only and sends a query`() {
            // when
            val refused =
                shouldThrow<IllegalStateException> {
                    registryOf(tool("account_read_widget", TestQuery::class, readOnly = false))
                }

            // then
            refused.message shouldContain
                "Tool account_read_widget isn't read-only but sends a query"
        }
    }

    @Nested
    inner class `Listing for an account` {
        private val registry =
            registryOf(
                tool("cellar_read_wine", TestProductQuery::class, true),
                tool("account_add_widget"),
                tool("cellar_add_wine", TestProductCommand::class),
            )

        @Test
        fun `lists a base module's tools, but no product's while it's off`() {
            // when
            val listed = registry.listFor(account)

            // then
            listed.map { it.name } shouldContainExactly listOf("account_add_widget")
        }

        @Test
        fun `lists a product's tools while it's on, sorted by name`() {
            // given
            productsOn += Module.CELLAR

            // when
            val listed = registry.listFor(account)

            // then
            listed.map { it.name } shouldContainExactly
                listOf("account_add_widget", "cellar_add_wine", "cellar_read_wine")
        }

        @Test
        fun `asks once for each product, whatever its number of tools`() {
            // when
            registry.listFor(account)

            // then
            asked shouldContainExactly listOf(Module.CELLAR)
        }
    }

    private fun registryOf(
        vararg tools: ToolDefinition<*>,
        routes: UseCaseRoutes =
            routesOf(
                TestUseCase(),
                TestQueryUseCase(),
                TestOutsideUseCase(),
                TestProductUseCase(),
                TestProductQueryUseCase(),
            ),
        open: Set<Permission> = OPEN,
    ): ToolRegistry {
        val factory = StaticListableBeanFactory()
        tools.forEachIndexed { index, tool -> factory.addBean("tool$index", tool) }
        val catalogue = PermissionCatalogue(listOf(Permissions(open)))
        return ToolRegistry(
            factory.getBeanProvider(ToolDefinition::class.java),
            routes,
            catalogue,
            gate,
        )
    }

    private fun routesOf(vararg useCases: UseCase<*, *>): UseCaseRoutes {
        val factory = StaticListableBeanFactory()
        useCases.forEachIndexed { index, useCase -> factory.addBean("useCase$index", useCase) }
        val provider: ObjectProvider<UseCase<*, *>> = factory.getBeanProvider(UseCase::class.java)
        return UseCaseRoutes(provider)
    }

    private fun tool(
        name: String,
        sends: KClass<*> = TestCommand::class,
        readOnly: Boolean = false,
    ): ToolDefinition<NoInput> =
        object : ToolDefinition<NoInput>(
            name = name,
            title = name,
            description = name,
            input = NoInput::class,
            output = typeOf<Any>(),
            sends = sends,
            hints = ToolHints(readOnly = readOnly),
        ) {
            override fun run(input: NoInput): Any = error("never called")
        }

    private fun useCaseOf(permission: Permission): UseCase<*, *> =
        object : CommandUseCase<TestCommand, CurrentCall> {
            override val permission = permission

            override fun execute(input: TestCommand): CurrentCall = error("never run")
        }

    private class Permissions(
        override val agents: Set<Permission>,
    ) : DeclaredPermissions {
        override val roles = agents
    }

    private companion object {
        val OPEN =
            setOf(
                TestPermissions.WIDGETS_ADD,
                TestPermissions.WIDGETS_READ,
                TestPermissions.WINES_ADD,
                TestPermissions.WINES_READ,
            )
    }
}
