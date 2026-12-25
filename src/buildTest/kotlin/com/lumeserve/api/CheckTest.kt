package com.lumeserve.api

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class CheckTest(
    @param:TempDir private val dir: Path,
) {
    private val project = File(System.getProperty("lume.projectDir"))

    @Test
    fun `a formatting violation fails the check`() {
        val result = checkWith("fun   unformatted( ) = 1")

        result.task(":spotlessKotlinCheck")?.outcome shouldBe TaskOutcome.FAILED
        result.output shouldContain "format violations"
    }

    @Test
    fun `a detekt violation fails the check`() {
        val result = checkWith("fun unsafe(text: String?): Int = text!!.length\n")

        result.task(":detektMain")?.outcome shouldBe TaskOutcome.FAILED
        result.output shouldContain "UnsafeCallOnNullableType"
    }

    private fun checkWith(source: String): BuildResult {
        copyBuild()
        writeSource(source)
        return GradleRunner
            .create()
            .withProjectDir(dir.toFile())
            .withGradleInstallation(File(System.getProperty("lume.gradleHome")))
            .withTestKitDir(File(System.getProperty("lume.gradleUserHome")))
            .withArguments("check", "--continue", "-x", "test", "-x", "integrationTest")
            .buildAndFail()
    }

    private fun copyBuild() {
        listOf(
            "settings.gradle.kts",
            "build.gradle.kts",
            "gradle/libs.versions.toml",
            ".editorconfig",
            "config/detekt/detekt.yml",
        ).forEach { path -> project.resolve(path).copyTo(dir.resolve(path).toFile()) }
    }

    private fun writeSource(source: String) {
        val file = dir.resolve("src/main/kotlin/Violation.kt").toFile()
        file.parentFile.mkdirs()
        file.writeText(source)
    }
}
