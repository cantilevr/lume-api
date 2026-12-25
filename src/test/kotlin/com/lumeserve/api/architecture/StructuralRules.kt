package com.lumeserve.api.architecture

import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.declaration.type.KoTypeDeclaration

object StructuralRules {
    private const val ROOT = "com.lumeserve.api"
    private val jooqImport =
        Regex(
            """^${Regex.escape(ROOT)}\.(?:([a-z-]+)\.internal\.adapter|(platform))""" +
                """\.persistence\.jooq(\..*)?$""",
        )
    private val coreForbidden =
        listOf("org.springframework.web.", "org.springframework.http.", "org.jooq.")
    private val systemClock =
        Regex(
            listOf(
                """\b(Instant|LocalDate|LocalDateTime|LocalTime|OffsetDateTime|OffsetTime)\.now\(\s*\)""",
                """\b(ZonedDateTime|Year|YearMonth|MonthDay)\.now\(\s*\)""",
                """\bSystem\.currentTimeMillis\(""",
                """\bClock\.system(UTC|DefaultZone)?\(""",
                """\bDate\(\s*\)""",
            ).joinToString("|"),
        )
    private val sharedState =
        listOf(
            """\bTestClock\s*\)\s*\.\s*(advance|set)\b""",
            """\bOutputCaptureExtension\b""",
            """\bCapturedOutput\b""",
            """\bSentryEvents\b""",
            """\bListAppender\b""",
        ).map(::Regex)
    private val slowImports =
        listOf(
            "org.springframework.boot.test.context.",
            "org.springframework.test.context.",
            "org.testcontainers.",
            "com.github.tomakehurst.wiremock.",
            "$ROOT.platform.testing.fixtures.TestDatabase",
            "$ROOT.platform.testing.fixtures.TestPostgres",
        )
    private val readOnly = Regex("""readOnly\s*=\s*true""")
    private val mappings =
        setOf(
            "RequestMapping",
            "GetMapping",
            "PostMapping",
            "PutMapping",
            "PatchMapping",
            "DeleteMapping",
        )
    private const val ACCOUNT_ID = "$ROOT.shared.AccountId"
    private const val PORT_PACKAGE = ".internal.core.application.port"
    private val acrossAccounts = setOf("account", "identity")

    /** Repository methods that read across every account on purpose (see `patterns/tenancy.md`). */
    private val readAcrossAccounts = setOf("cellar" to "SellerRepository.withPublished")
    private val literalOrComment =
        Regex(
            listOf(
                "\"\"\"[\\s\\S]*?\"\"\"",
                """"(?:[^"\\\n]|\\.)*"""",
                """'(?:[^'\\\n]|\\.)+'""",
                """/\*[\s\S]*?\*/""",
                """//[^\n]*""",
                """`[^`\n]*`""",
            ).joinToString("|"),
        )
    private val notNewline = Regex("""[^\n]""")
    private val packageOrImport = Regex("""^\s*(package|import)\s""")
    private val qualifiedName =
        Regex("""\b(?:kotlin|[a-z][A-Za-z0-9_]*(?:\.[a-z][A-Za-z0-9_]*)+)\.[A-Z]\w*""")
    private val mutableType =
        Regex("""\b(Mutable[A-Z]\w*|ArrayList|HashMap|HashSet|LinkedHashMap|LinkedHashSet)\b""")

    fun qualifiedNames(scope: KoScope): List<String> =
        scope.files
            .filterNot { "/jooq/" in it.path }
            .flatMap { file ->
                codeOf(file.text).lineSequence().flatMapIndexed { index, line ->
                    if (packageOrImport.containsMatchIn(line)) {
                        emptySequence()
                    } else {
                        qualifiedName.findAll(line).map { "${file.path}:${index + 1}: ${it.value}" }
                    }
                }
            }

    private fun codeOf(text: String): String =
        literalOrComment.replace(text) { it.value.replace(notNewline, " ") }

    fun otherModulesJooq(scope: KoScope): List<String> =
        scope.files.flatMap { file ->
            file.imports
                .map { it.name }
                .filter { name -> jooqOwner(name).let { it != null && it != moduleOf(file) } }
                .map { "${file.path} imports $it" }
        }

    fun domainImportsApplicationOrAdapter(scope: KoScope): List<String> =
        scope.files
            .filter { it.packagee?.name?.contains(".internal.core.domain") == true }
            .flatMap { file ->
                file.imports
                    .filter {
                        it.name.contains(".internal.core.application") ||
                            it.name.contains(".internal.adapter")
                    }.map { "${file.path} imports ${it.name}" }
            }

    fun coreImportsSpringWebOrJooq(scope: KoScope): List<String> =
        scope.files
            .filter { it.packagee?.name?.contains(".internal.core") == true }
            .flatMap { file ->
                file.imports
                    .filter { import -> coreForbidden.any { import.name.startsWith(it) } }
                    .map { "${file.path} imports ${it.name}" }
            }

    fun notValueClasses(scope: KoScope): List<String> =
        scope
            .classes(includeNested = true)
            .filter { it.name.endsWith("Id") || isSingleValue(it) }
            .filterNot { it.hasValueModifier }
            .map { it.fullyQualifiedName ?: it.name }

    fun fieldInjection(scope: KoScope): List<String> =
        scope
            .properties(includeNested = true)
            .filter { it.hasAnnotationWithName("Autowired") || it.hasAnnotationWithName("Inject") }
            .map { "${it.path}: ${it.name}" }

    fun systemClockReads(scope: KoScope): List<String> =
        scope.files
            .filterNot { it.packagee?.name == "$ROOT.platform.jobs" && it.name == "ClockConfig" }
            .flatMap { file -> systemClock.findAll(file.text).map { "${file.path}: ${it.value}" } }

    fun idsWithoutKind(scope: KoScope): List<String> =
        scope
            .classes(includeNested = true)
            .filter { it.name.endsWith("Id") }
            .filterNot { printsKind(it) }
            .map { it.fullyQualifiedName ?: it.name }

    fun mutableCollectionsInSignatures(scope: KoScope): List<String> {
        val functions =
            scope
                .functions(includeNested = true, includeLocal = false)
                .filterNot { it.hasPrivateModifier }
                .flatMap { function ->
                    val types =
                        function.parameters.map { it.type.text } +
                            listOfNotNull(function.returnType?.text)
                    types
                        .filter { mutableType.containsMatchIn(it) }
                        .map { "${function.path}: ${function.name}($it)" }
                }
        val properties =
            scope
                .properties(includeNested = true)
                .filterNot { it.hasPrivateModifier }
                .mapNotNull { property -> property.type?.text?.let { property to it } }
                .filter { (_, type) -> mutableType.containsMatchIn(type) }
                .map { (property, type) -> "${property.path}: ${property.name}: $type" }
        val constructors =
            scope
                .classes(includeNested = true)
                .flatMap { cls ->
                    cls.primaryConstructor
                        ?.parameters
                        .orEmpty()
                        .filterNot { it.isVal || it.isVar }
                        .map { cls to it }
                }.filter { (_, parameter) -> mutableType.containsMatchIn(parameter.type.text) }
                .map { (cls, parameter) ->
                    "${cls.path}: ${cls.name}(${parameter.name}: ${parameter.type.text})"
                }
        return functions + properties + constructors
    }

    fun endpointsNotNamingWhatTheySend(scope: KoScope): List<String> =
        scope
            .functions(includeNested = true, includeLocal = false)
            .filter { function -> function.annotations.any { it.name in mappings } }
            .filterNot { it.hasAnnotationWithName("Sends") }
            .filterNot { it.isHidden() }
            .map { "${it.path}: ${it.name}" }

    private fun KoFunctionDeclaration.isHidden(): Boolean {
        val owner = containingDeclaration as? KoClassDeclaration
        return hasAnnotationWithName("Hidden") || owner?.hasAnnotationWithName("Hidden") == true
    }

    fun transactionsWithoutOneAccount(scope: KoScope): List<String> {
        val methods =
            scope
                .functions(includeNested = true, includeLocal = false)
                .filter { it.hasAnnotationWithName("Transactional") }
                .filterNot {
                    it.hasAnnotationWithName("OutsideAccount") ||
                        it.hasAnnotationWithName("EveryAccount")
                }.filter { function ->
                    function.parameters.count { it.hasAnnotationWithName("InAccount") } != 1
                }.map { "${it.path}: ${it.name}" }
        val classes =
            scope
                .classes(includeNested = true)
                .filter { it.hasAnnotationWithName("Transactional") }
                .map { "${it.path}: ${it.name} is @Transactional as a whole" }
        return methods + classes
    }

    fun everyAccountTransactionsThatCouldWriteOrNameAnAccount(scope: KoScope): List<String> =
        scope
            .functions(includeNested = true, includeLocal = false)
            .filter { it.hasAnnotationWithName("EveryAccount") }
            .filter { function ->
                val transactional = function.annotations.firstOrNull { it.name == "Transactional" }
                transactional == null ||
                    !readOnly.containsMatchIn(transactional.text) ||
                    function.hasAnnotationWithName("OutsideAccount") ||
                    function.parameters.any { it.hasAnnotationWithName("InAccount") }
            }.map { "${it.path}: ${it.name}" }

    fun transactionTemplatesOutsidePlatform(scope: KoScope): List<String> =
        scope.files
            .filterNot { it.packagee?.name?.startsWith("$ROOT.platform") == true }
            .flatMap { file ->
                file.imports
                    .filter {
                        it.name ==
                            "org.springframework.transaction.support.TransactionTemplate"
                    }.map { "${file.path} imports ${it.name}" }
            }

    fun driverImportsOutsidePlatform(scope: KoScope): List<String> =
        scope.files
            .filterNot { it.packagee?.name?.startsWith("$ROOT.platform") == true }
            .flatMap { file ->
                file.imports
                    .filter { it.name.startsWith("org.postgresql.") }
                    .map { "${file.path} imports ${it.name}" }
            }

    fun repositoryMethodsWithoutAnAccount(scope: KoScope): List<String> =
        scope
            .interfaces(includeNested = false)
            .filter { it.name.endsWith("Repository") }
            .filter { it.packagee?.name?.endsWith(PORT_PACKAGE) == true }
            .filterNot { moduleOf(it.containingFile) in acrossAccounts }
            .flatMap { repository ->
                repository
                    .functions(includeNested = false, includeLocal = false)
                    .filterNot { function -> function.parameters.any { carriesAccount(it.type) } }
                    .filterNot {
                        moduleOf(repository.containingFile) to "${repository.name}.${it.name}" in
                            readAcrossAccounts
                    }.map { "${it.path}: ${repository.name}.${it.name}" }
            }

    private fun carriesAccount(type: KoTypeDeclaration): Boolean {
        val cls = classOf(type) ?: return false
        return cls.fullyQualifiedName == ACCOUNT_ID ||
            cls.properties(includeNested = false).any { property ->
                property.type?.let(::classOf)?.fullyQualifiedName == ACCOUNT_ID
            }
    }

    private fun classOf(type: KoTypeDeclaration): KoClassDeclaration? =
        type.sourceDeclaration?.asClassDeclaration()

    fun platformImportsAModule(scope: KoScope): List<String> =
        scope.files
            .filter { it.packagee?.name?.let(::inPlatform) == true }
            .flatMap { file ->
                file.imports
                    .filter { it.name.startsWith("$ROOT.") }
                    .filterNot { inPlatform(it.name) || it.name.startsWith("$ROOT.shared.") }
                    .map { "${file.path} imports ${it.name}" }
            }

    private fun inPlatform(name: String): Boolean =
        name == "$ROOT.platform" || name.startsWith("$ROOT.platform.")

    private fun jooqOwner(import: String): String? =
        jooqImport.find(import)?.groupValues?.let { it[1].ifEmpty { it[2] } }

    private fun moduleOf(file: KoFileDeclaration): String? =
        file.packagee
            ?.name
            ?.removePrefix("$ROOT.")
            ?.takeIf { it != file.packagee?.name }
            ?.substringBefore('.')

    private fun isSingleValue(cls: KoClassDeclaration): Boolean {
        val properties =
            cls.primaryConstructor
                ?.parameters
                .orEmpty()
                .filter { it.isVal || it.isVar }
        return inValueHome(cls) &&
            properties.size == 1 &&
            properties.none { it.isVar } &&
            !cls.hasEnumModifier &&
            !cls.hasAnnotationModifier &&
            !cls.hasAbstractModifier &&
            !cls.hasSealedModifier &&
            cls.parents().none { it.text.contains("(") }
    }

    private fun inValueHome(cls: KoClassDeclaration): Boolean {
        val pkg = cls.packagee?.name ?: return false
        return pkg == "$ROOT.shared" || pkg.startsWith("$ROOT.shared.") ||
            pkg.contains(".internal.core.domain")
    }

    private fun printsKind(cls: KoClassDeclaration): Boolean {
        val kind = kebab(cls.name.removeSuffix("Id"))
        val toString =
            cls.functions().firstOrNull { it.name == "toString" && it.hasOverrideModifier }
                ?: return false
        return toString.text.contains("\"$kind:\$value\"") ||
            toString.text.contains("\"$kind:\${value}\"")
    }

    private fun kebab(name: String): String =
        name.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), "-").lowercase()

    fun sharedStateWithoutIsolated(scope: KoScope): List<String> {
        val classes =
            scope
                .classes(includeNested = true, includeLocal = false)
                .filter { it.containingFile.name.endsWith("Test") }
        val clocks = classes.flatMap(::testClockNames).toSet()
        val isolated =
            classes
                .filter { it.hasAnnotationWithName("Isolated") }
                .mapNotNull { it.fullyQualifiedName }
        return classes
            .filter { touchesSharedState(ownText(it), clocks) }
            .map { it.fullyQualifiedName ?: it.name }
            .filterNot { name -> isolated.any { name == it || name.startsWith("$it.") } }
    }

    fun slowTestsWithoutTag(scope: KoScope): List<String> {
        val classes = scope.classes(includeNested = false, includeLocal = false)
        val slow = classes.filter(::isTaggedSlow).mapNotNull { it.fullyQualifiedName }.toSet()
        return classes
            .filter { it.name.endsWith("Test") }
            .filter { startsSomethingSlow(it.containingFile) }
            .filterNot { isTaggedSlow(it) || extendsAny(it, slow) }
            .map { it.fullyQualifiedName ?: it.name }
    }

    private fun isTaggedSlow(cls: KoClassDeclaration): Boolean =
        cls.annotations.any { it.name == "Tag" && it.text.contains("\"slow\"") }

    private fun extendsAny(
        cls: KoClassDeclaration,
        names: Set<String>,
    ): Boolean =
        cls.parentClasses(indirectParents = true).any { parent ->
            parent.sourceDeclaration?.asClassDeclaration()?.fullyQualifiedName in names
        }

    private fun startsSomethingSlow(file: KoFileDeclaration): Boolean =
        file.imports.any { import -> slowImports.any { import.name.startsWith(it) } }

    private fun testClockNames(declaration: KoClassDeclaration): List<String> =
        declaration.primaryConstructor
            ?.parameters
            .orEmpty()
            .filter { it.type.name == "TestClock" }
            .map { it.name } +
            declaration
                .properties(includeNested = false)
                .filter { it.type?.name == "TestClock" }
                .map { it.name } +
            declaration
                .functions(includeNested = false, includeLocal = false)
                .flatMap { it.parameters }
                .filter { it.type.name == "TestClock" }
                .map { it.name }

    private fun ownText(declaration: KoClassDeclaration): String =
        declaration
            .classes(includeNested = false)
            .fold(declaration.text) { text, nested -> text.replace(nested.text, "") }

    private fun touchesSharedState(
        text: String,
        clocks: Set<String>,
    ): Boolean = movesClock(text, clocks) || sharedState.any { it.containsMatchIn(text) }

    private fun movesClock(
        text: String,
        clocks: Set<String>,
    ): Boolean {
        if (clocks.isEmpty()) return false
        val names = clocks.joinToString("|") { Regex.escape(it) }
        return Regex("""\b($names)\s*\??\s*\.\s*(advance|set)\b|\b($names)::(advance|set)\b""")
            .containsMatchIn(text)
    }
}
