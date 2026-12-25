package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestPostgres
import com.lumeserve.api.platform.testing.fixtures.module.TestModuleMigration
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.jooq.codegen.GenerationTool
import org.jooq.meta.jaxb.Configuration
import org.jooq.meta.jaxb.Database
import org.jooq.meta.jaxb.ForcedType
import org.jooq.meta.jaxb.Generate
import org.jooq.meta.jaxb.Generator
import org.jooq.meta.jaxb.Jdbc
import org.jooq.meta.jaxb.Logging
import org.jooq.meta.jaxb.Target
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

@IntegrationTest
class JooqClassesTest {
    private val migrations = Migrations(TestPostgres.app, TestPostgres.OWNER, TestPostgres.OWNER)

    @Test
    fun `the committed jOOQ classes are the ones the migrations generate`(
        @TempDir generated: File,
    ) {
        val targets = targets()
        migrate(targets)

        targets.forEach { generate(it, File(generated, it.schema.name)) }

        if (System.getProperty("lume.jooq.write") == "true") write(targets, generated)

        withClue("the jOOQ classes are out of date: run ./gradlew integrationTest -PwriteJooq") {
            targets.associateWith { filesIn(File(it.directory)) } shouldBe
                targets.associateWith { filesIn(it.generatedIn(generated)) }
        }
    }

    private fun targets(): List<JooqTarget> =
        listOf(JooqTarget.of(Schema.platform, MAIN)) +
            Schema.ofModules().map { JooqTarget.of(it, MAIN) } +
            JooqTarget.of(TestModuleMigration.schema, TEST)

    private fun migrate(targets: List<JooqTarget>) {
        targets.forEach { migrations.migrate(it.schema) }
    }

    private fun generate(
        target: JooqTarget,
        root: File,
    ) {
        GenerationTool.generate(
            Configuration()
                .withLogging(Logging.WARN)
                .withJdbc(
                    Jdbc()
                        .withDriver("org.postgresql.Driver")
                        .withUrl(TestPostgres.app.jdbcUrl)
                        .withUser(TestPostgres.OWNER)
                        .withPassword(TestPostgres.OWNER),
                ).withGenerator(
                    Generator()
                        .withName("org.jooq.codegen.KotlinGenerator")
                        .withDatabase(
                            Database()
                                .withName("org.jooq.meta.postgres.PostgresDatabase")
                                .withInputSchema(target.schema.name)
                                .withExcludes("flyway_schema_history")
                                .withIncludeRoutines(false)
                                .withIncludeSequences(false)
                                .withIncludeUDTs(false)
                                .withForcedTypes(
                                    ForcedType()
                                        .withName("INSTANT")
                                        .withIncludeTypes(
                                            "(?i)timestamptz.*|timestamp.*with time zone",
                                        ),
                                ),
                        ).withGenerate(
                            Generate()
                                .withRecords(true)
                                .withPojos(false)
                                .withDaos(false)
                                .withGeneratedAnnotation(false)
                                .withJavaTimeTypes(true)
                                .withKotlinNotNullRecordAttributes(true),
                        ).withTarget(
                            Target()
                                .withPackageName(target.packageName)
                                .withDirectory(root.path)
                                .withClean(true),
                        ),
                ),
        )
    }

    private fun write(
        targets: List<JooqTarget>,
        generated: File,
    ) {
        targets.forEach { target ->
            val committed = File(target.directory)
            committed.deleteRecursively()
            target.generatedIn(generated).copyRecursively(committed)
        }
    }

    private fun filesIn(directory: File): Map<String, String> =
        directory
            .walkTopDown()
            .filter { it.isFile }
            .associate { it.relativeTo(directory).path to it.readText() }

    private companion object {
        const val MAIN = "src/main/kotlin"
        const val TEST = "src/test/kotlin"
    }
}

data class JooqTarget(
    val schema: Schema,
    val packageName: String,
    val directory: String,
) {
    fun generatedIn(generated: File) =
        File(File(generated, schema.name), packageName.replace('.', '/'))

    companion object {
        fun of(
            schema: Schema,
            sources: String,
        ): JooqTarget {
            val pkg = schema.location.substringBeforeLast("/migration") + "/jooq"
            return JooqTarget(schema, pkg.replace('/', '.'), "$sources/$pkg")
        }
    }
}
