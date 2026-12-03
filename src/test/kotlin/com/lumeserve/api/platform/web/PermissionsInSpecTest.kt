package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.command.Command
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.UseCase
import com.lumeserve.api.platform.command.UseCaseRoutes
import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCase
import io.kotest.matchers.shouldBe
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.security.SecurityRequirement
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.web.method.HandlerMethod

class PermissionsInSpecTest {
    private val customiser =
        PermissionsInSpec().operationPermissions(
            routes(TestUseCase(), LookUseCase()),
            PermissionCatalogue(listOf(Declared)),
        )

    @Test
    fun `an operation the anonymous actor may call needs no credentials`() {
        // when
        val operation = customised("look")

        // then
        operation.security shouldBe
            listOf(
                SecurityRequirement(),
                SecurityRequirement().addList("session", TestPermissions.WIDGETS_LOOK.key),
            )
    }

    @Test
    fun `an operation only a role grants needs the session`() {
        // when
        val operation = customised("add")

        // then
        operation.security shouldBe
            listOf(SecurityRequirement().addList("session", TestPermissions.WIDGETS_ADD.key))
    }

    private fun customised(method: String): Operation =
        customiser.customize(Operation(), HandlerMethod(Endpoints(), method))

    private fun routes(vararg useCases: UseCase<*, *>): UseCaseRoutes {
        val factory = StaticListableBeanFactory()
        useCases.forEachIndexed { index, useCase -> factory.addBean("useCase$index", useCase) }
        return UseCaseRoutes(factory.getBeanProvider(UseCase::class.java))
    }

    private object Declared : DeclaredPermissions {
        override val roles = setOf(TestPermissions.WIDGETS_ADD)
        override val anonymous = setOf(TestPermissions.WIDGETS_LOOK)
    }

    data object LookCommand : Command<Unit>

    private class LookUseCase : CommandUseCase<LookCommand, Unit> {
        override val permission = TestPermissions.WIDGETS_LOOK

        override fun execute(input: LookCommand) = Unit
    }

    class Endpoints {
        @Sends(LookCommand::class)
        fun look() = Unit

        @Sends(TestCommand::class)
        fun add() = Unit
    }
}
