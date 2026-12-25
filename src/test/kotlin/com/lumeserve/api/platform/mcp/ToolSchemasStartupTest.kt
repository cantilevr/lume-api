package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.StaticListableBeanFactory
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import kotlin.reflect.typeOf

class ToolSchemasStartupTest {
    @Test
    fun `takes tools every one of whose schemas a file holds`() {
        // when
        val schemas = schemasOf(tool("account_add_widget"), writing = false)

        // then
        schemas.inputOf(tool("account_add_widget"))["type"] shouldBe "object"
    }

    @Test
    fun `refuses tools no file holds the schemas of, naming them`() {
        // when
        val refused =
            shouldThrow<IllegalStateException> {
                schemasOf(
                    tool("account_unwritten_widget"),
                    tool("account_add_widget"),
                    tool("account_another_widget"),
                    writing = false,
                )
            }

        // then
        refused.message shouldBe
            "No mcp-tools.json holds the schemas of " +
            "[account_another_widget, account_unwritten_widget]: " +
            "run ./gradlew integrationTest -PwriteMcpTools"
    }

    @Test
    fun `takes a tool no file holds while the files are written, with a bare object`() {
        // when
        val schemas = schemasOf(tool("account_unwritten_widget"), writing = true)

        // then
        schemas.inputOf(tool("account_unwritten_widget")) shouldBe mapOf("type" to "object")
        schemas.outputOf(tool("account_unwritten_widget")) shouldBe null
    }

    private fun schemasOf(
        vararg tools: ToolDefinition<*>,
        writing: Boolean,
    ): ToolSchemas {
        val factory = StaticListableBeanFactory()
        tools.forEachIndexed { index, tool -> factory.addBean("tool$index", tool) }
        return ToolSchemas(JSON, factory.getBeanProvider(ToolDefinition::class.java), writing)
    }

    private fun tool(name: String): ToolDefinition<NoInput> =
        object : ToolDefinition<NoInput>(
            name = name,
            title = name,
            description = name,
            input = NoInput::class,
            output = typeOf<Any>(),
            sends = TestCommand::class,
            hints = ToolHints(readOnly = false),
        ) {
            override fun run(input: NoInput): Any = error("never called")
        }

    private companion object {
        val JSON: JsonMapper =
            JsonMapper
                .builder()
                .addModule(
                    KotlinModule.Builder().build(),
                ).build()
    }
}
