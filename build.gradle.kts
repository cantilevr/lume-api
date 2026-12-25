plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
}

group = "com.lumeserve"

kotlin {
    jvmToolchain(25)
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
        allWarningsAsErrors = true
    }
}

dependencyManagement {
    imports {
        mavenBom(
            libs.spring.modulith.bom
                .get()
                .toString(),
        )
        mavenBom(
            libs.aws.sdk.bom
                .get()
                .toString(),
        )
        mavenBom(
            libs.sentry.bom
                .get()
                .toString(),
        )
    }
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.kotlin.reflect)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.springdoc.webmvc.api)
    implementation(libs.java.uuid.generator)
    implementation(libs.spring.boot.starter.jooq)
    implementation(libs.spring.boot.starter.aspectj)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.mail)
    implementation(libs.shedlock.spring)
    implementation(libs.shedlock.provider.jdbc.template)
    implementation(libs.spring.boot.micrometer.tracing.opentelemetry)
    implementation(libs.micrometer.tracing.bridge.otel)
    implementation(libs.micrometer.registry.prometheus)
    implementation(libs.opentelemetry.exporter.otlp)
    implementation(libs.datasource.micrometer.spring.boot)
    implementation(libs.sentry.spring.boot.starter)
    implementation(libs.sentry.logback)
    implementation(libs.aws.sdk.s3) {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
    }
    implementation(libs.jmustache)
    implementation(libs.httpclient5)
    implementation(libs.mcp.core)
    implementation(libs.mcp.json.jackson3)
    implementation(libs.mcp.spring.webmvc)
    implementation(libs.spring.modulith.starter.jdbc)
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.konsist)
    testImplementation(libs.spring.boot.resttestclient)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.wiremock.standalone)
    testImplementation(libs.jooq.codegen)
    testImplementation(libs.jooq.meta)
}

tasks.processResources {
    from("mcp-tools.json")
}

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter()
            targets.configureEach {
                testTask.configure {
                    val write = providers.gradleProperty("writeOpenApi").isPresent
                    val writeJooq = providers.gradleProperty("writeJooq").isPresent
                    val writeTools = providers.gradleProperty("writeMcpTools").isPresent
                    systemProperty("lume.openapi.write", write)
                    systemProperty("lume.jooq.write", writeJooq)
                    systemProperty("lume.tools.write", writeTools)
                    useJUnitPlatform { includeTags("slow") }
                    maxHeapSize = "1g"
                    jvmArgs("-Duser.timezone=Europe/Lisbon")
                    systemProperty("logging.structured.format.console", "logstash")
                    systemProperty("spring.datasource.hikari.minimum-idle", "2")
                    systemProperty("lume.files.bucket", "lume-files")
                    systemProperty("lume.files.endpoint", "http://localhost:9000")
                    systemProperty("lume.files.access-key-id", "test")
                    systemProperty("lume.files.secret-access-key", "test")
                    systemProperty("lume.files.public-base-url", "https://files.test")
                    inputs.files("openapi.json", "openapi-admin.json")
                    inputs.files(fileTree("src") { include("**/jooq/**") }).withPropertyName("jooq")
                    if (write || writeJooq || writeTools) outputs.upToDateWhen { false }
                }
            }
        }
        register<JvmTestSuite>("buildTest") {
            useJUnitJupiter()
            dependencies {
                implementation(gradleTestKit())
                implementation(libs.kotest.assertions.core)
            }
            targets.configureEach {
                testTask.configure {
                    systemProperty("lume.projectDir", rootDir.absolutePath)
                    systemProperty("lume.gradleHome", gradle.gradleHomeDir?.absolutePath.orEmpty())
                    systemProperty("lume.gradleUserHome", gradle.gradleUserHomeDir.absolutePath)
                    inputs.files(
                        "settings.gradle.kts",
                        "build.gradle.kts",
                        "gradle/libs.versions.toml",
                        ".editorconfig",
                        "config/detekt/detekt.yml",
                    )
                }
            }
        }
    }
}

val cheapTest =
    tasks.register<Test>("cheapTest") {
        description = "Runs the tests that start no Spring context, container or WireMock."
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        testClassesDirs =
            sourceSets.test
                .get()
                .output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnitPlatform { excludeTags("slow") }
        jvmArgs("-Duser.timezone=Europe/Lisbon")
        inputs.files(fileTree("src") { include("**/*.kt") }).withPropertyName("sources")
    }

spotless {
    kotlin {
        target("src/**/*.kt")
        targetExclude("**/jooq/**")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        ktlint(libs.versions.ktlint.get())
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom("config/detekt/detekt.yml")
}

tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
    exclude("**/jooq/**")
}

val detektKotlin =
    libs.versions.detekt.kotlin
        .get()

configurations.matching { it.name.startsWith("detekt") }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") {
            useVersion(detektKotlin)
        }
    }
}

tasks.check {
    dependsOn(
        cheapTest,
        "detektMain",
        "detektTest",
        "detektBuildTest",
        testing.suites.named("buildTest"),
    )
}
