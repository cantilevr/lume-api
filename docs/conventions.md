# Conventions

How the API's code is written, and which tool enforces each rule. What every lume repo follows is in
`lume-backlog`'s Engineering conventions.

| Piece | Choice |
|---|---|
| Java | JDK 25, the current long-term release |
| Kotlin | The current 2.x release |
| Framework | Spring Boot 4, on Spring Framework 7, with Spring Modulith |
| Persistence | jOOQ, and Flyway (see `patterns/tenancy.md`) |
| Build | Gradle 9, Kotlin DSL, one project: the modules are packages, as Spring Modulith wants. Versions in `gradle/libs.versions.toml` |
| Format | ktlint's official Kotlin style, with a 100-character line, through Spotless. The generated jOOQ classes are left out, as they are from detekt |
| Lint | detekt, with its defaults and the rules below. The 2.0 pre-release until 2.0 is out: 1.23 can't run on JDK 25. A constructor may take up to 10 parameters (`LongParameterList`), so an entity can mirror its row. A class, interface, file or object may hold up to 20 functions besides its private ones (`TooManyFunctions`), so a step can be its own small named helper and a class still offers a bounded surface; `LongMethod` and `CyclomaticComplexMethod` keep each one short. `ReturnCount` doesn't count guard clauses (`if (...) return`, `?: return`), so a function can give up early before its one real result |
| Structure | Konsist, and Spring Modulith's verification |
| Image | A multi-stage `Dockerfile` in the repo, built for linux/arm64 only, the Hetzner server's platform, natively on GitHub's arm64 runner (`ubuntu-24.04-arm`): Gradle builds the jar on `eclipse-temurin:25-jdk`, and it runs on `eclipse-temurin:25-jre`, as a non-root user |
| Tests | JUnit 6, Spring's test support, Kotest's assertions, Testcontainers (see `patterns/testing.md`) |

The exact versions are set when the repo is, and kept current by Renovate.

## Code style

| Rule | Enforced by |
|---|---|
| A public method reads as a recipe: the steps it takes, in order, each a well-named private method that holds the work, when that reads better than the work written out | Review |
| `val`, not `var`, unless the value really changes | detekt `VarCouldBeVal` |
| No `!!` | detekt `UnsafeCallOnNullableType` |
| No `lateinit` outside tests | detekt `LateinitUsage` |
| A choice between cases is a `when` over a sealed type, with no `else`, so a new case fails to compile | Kotlin, and detekt `ElseCaseInsteadOfExhaustiveWhen` |
| A refusal is one of `Refusal`'s kinds (see `modules/platform/error/errors.md`); any other exception is a bug, never caught to hide it | detekt `TooGenericExceptionCaught`, `SwallowedException` |
| Ids and single values are `value class`es; commands, queries, views and events are `data class`es. An id is a class named `...Id`; a single value is a class with one `val` in its constructor, in `shared` or a module's `domain/`, that could be a value class: not an enum, annotation, abstract or sealed class, and with no superclass | Konsist |
| Dependencies come through the constructor, never `@Autowired` on a field | Konsist |
| Read-only collection types (`List`, `Set`, `Map`) in every signature | Konsist |
| No wildcard imports | ktlint |
| A type is imported, never named by its qualified name outside `package` and `import` lines, string literals and comments. The generated jOOQ classes are left out | Konsist |
| Where an imported name clashes, it's imported under the same alias in every file: `platform`'s `Command` and `Query` as `PlatformCommand` and `PlatformQuery`, and `Refused` as `PlatformRefused` | Review |
| Time comes from the injected `Clock`, never `Instant.now()` (see `patterns/time.md`) | Konsist |
| Logging goes through `LogContext` and `LogField`, never `println` (see `patterns/logging.md`) | detekt `ForbiddenMethodCall` |
| Comments only for what the code doesn't already say (see the Engineering conventions) | Review |
| Code a reader follows top to bottom on first read: plain types over clever generics, one job per class | Review |

## The structural rules

| Rule | From | Enforced by |
|---|---|---|
| A module is reached only through its `Api` and its events | `patterns/modules.md` | Spring Modulith's verification |
| Modules depend on each other one way, with no cycles | `patterns/modules.md` | Spring Modulith's verification |
| No module uses another's jOOQ classes, or `platform`'s | `patterns/modules.md` | Konsist |
| The domain imports nothing from `application/` or `adapter/`; the core imports neither Spring web nor jOOQ; only adapters import the adapter libraries | `patterns/modules.md` | Konsist |
| A front door's copy of a value type refuses the same values as the domain's | `patterns/modules.md` | A test |
| Every module has an entry in `Module`, and every base module's entry a module; a product's entry may have none yet | `patterns/modules.md` | A test |
| Every use case declares its `permission` | `patterns/permissions.md` | The compiler |
| Every endpoint names the command or query it sends, `@Sends`, but one kept out of the spec, `@Hidden` | `modules/platform/web/openapi.md` | Konsist |
| A `@Transactional` method has exactly one `@InAccount` parameter, unless it's `@OutsideAccount` or `@EveryAccount`; no class is `@Transactional` as a whole | `modules/platform/command/command-log.md` | Konsist |
| Every repository port method takes the account, an `AccountId` or a type with a property of type `AccountId`, in every module but `account` and `identity`; the one exception the rule names is `cellar`'s `SellerRepository.withPublished` | `patterns/tenancy.md` | Konsist |
| An `@EveryAccount` method is `@Transactional(readOnly = true)`, with no `@InAccount` parameter and no `@OutsideAccount` | `patterns/tenancy.md` | Konsist |
| No `TransactionTemplate` outside `platform` | `modules/platform/command/command-log.md` | Konsist |
| Nothing in `platform`, its code or its tests, imports a module's code: only `platform`'s and `shared`'s | `patterns/modules.md` | Konsist |
| Only `platform` imports the Postgres driver, `org.postgresql` | `modules/platform/persistence/persistence.md` | Konsist |
| No two `LockSpace` entries share a number | `modules/platform/command/command-log.md` | A test |
| An id's `toString()` prints its kind and its UUID | `patterns/logging.md` | Konsist |
| No metric tag ends in `_id` | `patterns/metrics.md` | `MetricTagGuard`, at startup |
| Every `@Scheduled` method has `@SchedulerLock`, whose name is a plain string | `modules/platform/jobs/jobs.md` | `Jobs`, at startup |
| A test that moves `TestClock`, reads captured output, reads Sentry's events or attaches a `ListAppender` is `@Isolated` | `patterns/testing.md` | Konsist |
| A test that starts a Spring context, a container or WireMock is marked `@IntegrationTest` | `patterns/testing.md` | Konsist |
| The committed `openapi.json` is the one the code generates | `patterns/testing.md` | A test |
| The committed `mcp-tools.json` is the one the code generates | `patterns/testing.md` | A test |
| Every collation of ours is neutral, on ICU's root locale, never a market's; a new one is added to the test's list | `modules/cellar/persistence.md` | A test |
| The committed jOOQ classes are the ones the migrations generate | `modules/platform/persistence/persistence.md` | A test |

## CI

`./gradlew check` runs the format check, detekt, the tests, Konsist and Spring Modulith's
verification. CI runs `./gradlew test`, without the integration tests, as a step before it (see
`patterns/testing.md`, "Kinds of tests"). Before both, CI builds the emails and runs
`pnpm --dir emails check` (Prettier and `tsc`), as `modules/notification/emails.md` says. Commitlint and oasdiff run as the Engineering conventions and the Development lifecycle
say.

`.githooks/pre-commit` checks every commit before it is made, on the whole repo as the commit would
hold it: the staged content, copied to `build/pre-commit/`, which is kept so that only what changed is
redone. It installs, builds and checks `emails/`, installs and checks `clients/`, then runs
`./gradlew check` without the integration tests and `buildTest`, whose code it still compiles and
lints; it leaves running those two to CI. It refuses the commit when one fails, and never changes or
stages a file.
