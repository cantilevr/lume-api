# Test fixtures

`platform`'s part of the test fixtures: the machinery's. Each module's builders and fakes live in
that module's own: `anAccount()` in `account`; `aPerson()`, `anOwner(account)`,
`makeOwner(account, person)`, `removeMembership(account, person)`, `aRequestedLink(person)`,
`cancelLink(link)` and `signedIn(person)` in `identity`; `FakeEmailSender` in `notification`;
`aListing()` in `listing`; `aWine()`, `aPublishedWine()`, `anImport()` and `FakeWineAgent` in `cellar`.

```mermaid
classDiagram
  class TestDatabase {
    <<TestConfiguration>>
    +jdbcConnectionDetails() JdbcConnectionDetails
    +flywayAsOwner() DynamicPropertyRegistrar
  }
  class TestPostgres {
    <<object>>
    +container PostgreSQLContainer
    +app JdbcConnectionDetails
  }
  TestDatabase ..> TestPostgres
  class IntegrationTest {
    <<annotation>>
  }
  class UseCaseTest {
    <<open>>
    +send(command, by Actor, occurredAt, commandId) R
    +ask(query, by Actor) R
  }
  class WebTest {
    <<open>>
    #client RestTestClient
  }
  class McpTest {
    <<open>>
    +callTool(name, arguments, token) ToolResult
    +listTools(token) Map
    +send(method, params, credentials, name) ResponseSpec
    +committed(tool, part) Any?
  }
  class TextValueType {
    +schema ValueSchema.Text
    +of(String?) Any
    +invalid String?
    +longerThan(Int) String
    +refusesWithItsSchemasCodes()
  }
  class Attempt {
    +attempt(block) Result~R~
    +refusalCode(result) String
    +refusalParams(result) Map
  }
  class QueryPlan {
    +planOf(run) String
  }
  class TestClock {
    +now() Instant
    +advance(by Duration)
    +set(to Instant)
  }
  class InCommand {
    +inAccount(account, work) R
  }
  class FakeFileStore {
    +files Map~FileKey, StoredFile~
    +put(key, bytes)
    +typeOf(key) FileType?
    +signedTypeOf(key) String?
    +signedTtlOf(key) Duration?
  }
  UseCaseTest ..> TestDatabase
  WebTest ..> TestDatabase
  UseCaseTest ..> Dispatcher : sends with CurrentCall bound to the actor
  TestClock --|> Clock
  FakeFileStore ..|> FileStore
  class TestStreamClient {
    +open(account, session) TestStream
    +next() StreamMessage
    +nothingWithin(duration)
  }
  class TestModule {
    <<test sources>>
    widget and widget_part tables, with account_id
    TestJobs
    Recorder, Locking, FixtureCommand
  }
  class TestUseCases {
    <<test sources>>
    TestCommand, TestQuery, TestOutsideCommand, TestProductCommand,
    TestProductQuery, TestPublicProductQuery
    CountedCommand, CountedOutsideCommand, ContextSeenCommand, FailingQuery
    their use cases, under TestPermissions
  }
  class TestTools {
    <<test sources>>
    AddWidgetTool, BreakWidgetTool, WaitWidgetTool, AddTestWineTool
  }
  class TestEvents {
    <<test sources>>
    WidgetAdded, WidgetPublisher, WidgetListener
    PublishWidgetCommand, HearWidgetCommand, their use cases
    Hearings, EventRows, EventBench
  }
  class WidgetSchemas {
    <<test sources>>
    widget.name, widget.size, widget.parts
    WidgetRequest, ChangeWidgetRequest
  }
  class TestGates {
    +grant(actor, account, permission)
    +turnOn(account, product)
  }
  TestGates ..|> PermissionGate
  TestGates ..|> ProductGate
  class CallController {
    GET /fixture/call
  }
  class LeakingController {
    GET /fixture/leak/marker
    GET /fixture/busy
  }
  class LogLines {
    <<object>>
    +of(output CapturedOutput) List~JsonNode~
    +from(output, logger) List~JsonNode~
  }
  class SentryEvents {
    +containing(marker) List
  }
  SentryEvents ..|> ITransportFactory
  class WebFixtures {
    <<TestConfiguration>>
    TestDatabase, CallController, RefusingController, LeakingController
    ThrowingFilter, MdcProbe, Spans
  }
  class Spans {
    +count() Int
    +since(count) List~SpanData~
    +inTrace(traceId) List~SpanData~
  }
  Spans ..|> SpanExporter
```

- `WebTest` is in `platform.testing`; `TestDatabase` and the other fixtures in
  `platform.testing.fixtures`.
- `platform.testing` also holds what a value schema's tests share: `refusalOf(build)`, the code a
  value type refuses with, and `TextValueType`, a text schema with its value type's `of`, whose
  `refusesWithItsSchemasCodes()` checks its `required`, `too_long` and `invalid` codes against the
  schema's rules (see `web/openapi.md`). `ValueCodesTest` uses them for `shared`'s values, and each
  module's `*ValueSchemasTest` for its own.
- `UseCaseTest` and `WebTest` are declared `open`, since detekt's analysis doesn't load the Spring
  compiler plugin that opens them, and would otherwise see every test that extends them as broken.
- A fixture that is a bean is a `@TestComponent`, never a `@Component`, `@Service` or bare
  `@RestController`: Spring Boot's tests leave it out of component scanning, so it exists only where a
  test imports it. A fixture controller scanned into every test would put its routes in the
  generated `openapi.json`.
- `TestDatabase` starts one Postgres container per run, at the managed database's major version.
  An init script creates `lume_owner` and `lume_app` as Terraform does in production. It hands
  Spring the container as `lume_app`, through a `JdbcConnectionDetails`, and Flyway's settings as
  `lume_owner`. Not `@ServiceConnection`: that connects as the container's own user, a superuser,
  which skips every policy. Migrations run on each Spring context's start, and only the first
  changes anything.
- `DSLContext.planOf` answers Postgres's plan for the last query it's given, with table scans and
  sorts turned off for the transaction: the tests' tables are too small for Postgres to choose an
  index otherwise. A plan that still sorts means no index serves the query's order.
- `TestDatabase` imports no module's fixtures, since `platform` imports no module's code. A module's
  fixture that every Spring context needs stays a `@TestComponent`, and the module imports it from a
  test-only auto-configuration, listed in `src/test/resources/META-INF/spring/`'s
  `AutoConfiguration.imports`, which every `@SpringBootTest` loads: `notification`'s
  `FakeEmailSender`, since the test configuration sets `lume.email.sender` to `fake`, so no context
  has a real sender (see `notification/testing.md`).
- Each Spring context keeps its own connection pools, and contexts start in parallel. The container
  allows 500 connections (`max_connections`, set in `TestDatabase`), tests keep at most 2 idle
  connections per pool (`spring.datasource.hikari.minimum-idle`, set on `integrationTest`), and a new test
  class reuses an existing context's imports where it can, such as `WebFixtures`.
- Tests log the cluster's JSON lines (`logging.structured.format.console`, set on `integrationTest`). A
  test reads its own lines with Spring Boot's `OutputCaptureExtension` and `LogLines`, finding them
  by the response's trace id or the job's name, and is `@Isolated`, since the capture is the JVM's one
  `System.out`.
- `LeakingController` logs and throws an email and a phone number, for the masking tests.
- `WebFixtures` is the one set of imports the web tests share, so they share one Spring context.
  `ThrowingFilter` fails inside the filter chain, for `/fixture/filter-boom`; `MdcProbe`, the
  outermost filter, keeps what each request left in the MDC; `Spans` keeps every exported span,
  flushing the tracer before it answers.
- `SentryEvents`, given as Sentry's transport with a DSN that goes nowhere, keeps every event Sentry
  would send, after `beforeSend`, with its JSON. A test that reads it is `@Isolated`, since Sentry's
  hub is the JVM's one.
- `UseCaseTest` starts the Spring context, with `TestUseCases`. `send` and `ask` bind `CurrentCall`
  to the given actor, `by`, as `CallFilter` would, and go through the real dispatcher. `send` takes
  the moment too, now by default, and the command id, as a client's `Idempotency-Key`: a fresh UUIDv7
  by default, the same one to send a retry, or none to send without a key. Each test takes the
  dispatcher and the clock in its constructor and passes them on.
- `CountedCommand` counts its runs in `Recorder` by name, and writes a widget in its account in one
  transaction, answering the `app.command_id` it saw. It can write nothing, read in a read-only
  transaction first, write twice, or end its write by refusing, trying later or failing.
  `CountedOutsideCommand` counts without naming an account, and can write in one it's given. The
  command log's tests send them.
- `CommandRows` claims a row as the dispatcher would, reads a command's row in its account, and ages
  it or sets its state or answer, for the command log's tests. `Locking` holds a `TransactionLocks` lock in a transaction until the
  test releases it.
- `Widgets` writes widgets directly, for the tests of row-level security, transactions and the
  history trigger. Each of its writing methods, and `Recorder.writeAround`, first calls
  `FixtureCommand.logUnlessRunning`: when no command is running, it logs a fresh command that wasn't
  claimed, through `CommandLog.written`, so the write runs inside a command, as every write to a
  customer table must. `Widgets.addOutsideCommand` skips it, for the test that such a write fails.
  `ErasingWidgets` calls `ChangeHistory.erase` on `test_module.widget`, the same way, after deleting
  a widget in the same transaction or on its own; `eraseOutsideCommand` skips the command, and
  `eraseOutsideAccount` calls `platform.erase_changes` in a transaction outside any account, and
  `eraseShadowingCatalog` first creates temporary tables named after the catalog's, claiming the
  table carries the history trigger. `eraseThroughOwnTable` names a temporary table carrying the
  trigger and a row with the id being erased, whose policy calls a temporary function that raises,
  so the test sees it if it ran.
  `widget_part` belongs to a widget, deleted with it by a cascading foreign key, for the trigger's
  test of cascades; `Widgets.addParts` adds them. A widget's `colour` (text) and `size` (a number)
  can be empty, for `KeysetTest`: `Widgets.addSorted` adds a widget with them, and `Widgets.sorted`
  reads a page of the account's widgets in a `Keyset`'s order, after a position.
- `CommandRows.changes` reads an account's `command_change` rows; `rewriteChanges` runs a jOOQ
  statement against them as the app, for the test that it can't.
- `TestUseCases` are the use cases the dispatcher's tests send: one in an account, a query, one
  outside any account, and one of a product (`cellar`). They're kept out of `TestModule`, so they
  aren't in the generated `openapi.json`.
- `TestTools` imports the fixture MCP tools, for the server's own tests, one class each as a
  module's are: `AddWidgetTool` (`account_add_widget`), which sends `TestCommand` and answers the
  call it saw; `AddTestWineTool` (`cellar_add_test_wine`), of a product; `BreakWidgetTool`, which fails; and
  `WaitWidgetTool`, refused with `TryLater`. `ToolSchemasTest` creates the tools `TestTools`
  imports, without registering them, so the registry of its context doesn't refuse them. Their
  permissions are open to agents only with `identity`'s `DeclaredTestPermissions`, which a test
  imports beside them.
- `TestGates` replaces both gates where a test imports it, as a `@Primary` bean over `identity`'s gate.
  It allows what a test grants, per actor and account, and has on what a test turns on, so parallel
  tests don't meet.
- `CallController` answers with the current call, for the tests of `CallFilter`.
- `McpTest` starts the context with its HTTP layer as `WebTest` does, and calls `/mcp` as an agent,
  on the 2026-07-28 revision: `callTool(name, arguments, token)` sends one `tools/call` with the
  token, a `String`, as `Authorization: Bearer`, and answers the tool's result, structured, or its
  problem; `listTools(token)` answers `tools/list`'s result; `send` sends any request, for a test
  that reads the answer itself; `committed(tool, part)` answers a tool's committed `input` or
  `output` schema, for a test of what `tools/list` gives it. It takes the
  token from the caller, so `platform.testing` imports nothing of `identity`: a module's test gets it
  from `identity`'s `aConnection(...)`, as `TestAgent.access`. Each module's tools are tested through it (see
  `mcp/mcp.md`).
- `WebTest` starts the context with its HTTP layer, for the endpoint tests, through `RestTestClient`.
  Each test takes the client in its constructor and passes it on: `class HealthTest(client:
  RestTestClient) : WebTest(client)`.
- `InCommand.inAccount(account, work)` runs work in a transaction in the account, inside a system
  call and a fixture command, as a product's command calls another module's front door: the
  front doors' tests use it, so a front door's writes run inside a command and join the caller's
  transaction.
- `attempt`, a top-level function, runs a block and returns its result or its refusal. `refusalCode` reads the refusal's
  code, and `refusalParams` its params, for `then` checks.
- `TestClock` replaces `ClockConfig`'s clock: a `@Primary` `@TestComponent` that `UseCaseTest` and
  `WebTest` import. It stays at the real time the context started, on a whole microsecond as the
  real clock ticks, moving only with `advance` or `set`, which also keeps to the microsecond. Tests
  that call `advance` or `set` are `@Isolated`.
- `FakeFileStore` keeps files in a map; a test finds its own by key, and stores one with `put`, at
  the clock's time. Like R2, each `put` or `copy` is a new version, with a fresh ETag and the clock's
  time, and `copy` refuses a version that's no longer there; `typeOf` is the type a copy stored.
  `signedTypeOf` and `signedTtlOf` are the type and lifetime an upload was signed with.
  It's a `@Primary` `@TestComponent` that `UseCaseTest` and `WebTest` import, so
  no test calls R2. Its URLs are made up (`https://uploads.test/<key>`, `https://files.test/<key>`).
- `integrationTest` sets placeholder `lume.files.*` settings, so `R2FileStore` can be made in every
  context; it calls nothing until used. `R2FileStoreTest`, the adapter's own test, runs against
  S3Mock in a container, started once per run. S3Mock doesn't check signatures and keeps a copy's
  first type, so the test reads the URL's signed headers, and the copy's request, instead.
- `TestModule` is a module that exists only in `platform`'s test sources, in
  `platform.testing.fixtures.module`,
  with its own migration, run into the `test_module` schema by `TestModuleMigration`, through
  `Migrations` like any module's, and its jOOQ classes in `platform.testing.fixtures.module.jooq`. The
  machinery's tests run against it: the dispatcher, claims and idempotency, the gates, row-level
  security, the command log, event delivery, and jobs. `TestJobs` has `@SchedulerLock` methods with
  no `@Scheduled`, so they run only when a test calls them.
- `TestEvents` holds an event and its listener. `PublishWidgetCommand` writes a widget and publishes
  `WidgetAdded` in its transaction, rolling back after publishing when asked. `WidgetListener`, named
  `test:hear-widget`, sends `HearWidgetCommand`, which `Hearings` records with the call and span it
  ran in; `Hearings` can make the listener fail the next few times, or its command refuse.
  `EventRows` reads a delivery's row in the registry by its event, and fails or completes it at a
  given attempt or moment. `EventBench` hands a test all four. The events tests import them,
  with `TestGates`, `CommandRows` and `Spans`, as `EventTests`, and so share one context.
- `WidgetSchemas` holds the test module's value schemas, for the spec's tests: `widget.name`, a text,
  `widget.size`, a number with a minimum and a maximum, and `widget.parts`, a number naming its own
  `too_small` code. `WidgetRequest` and `ChangeWidgetRequest` hold translated texts, one that can be
  left out and `Change`s of them, which `TranslatedTextSchemasTest` reads through `ModelConverters`;
  `ValueSchemasTest` writes the numbers through the customiser. Neither starts Spring, so
  `openapi.json` doesn't hold them.
- Scheduling is on in every test context, so the tests turn off every job's schedule (each job's
  cron setting is `-`) and slow Modulith's staleness check to daily (`src/test/resources/config/application.yaml`):
  it still runs once as each context starts. `JobsOffInTestsTest` checks that every job's schedule
  in the context reads as off, and `MetricsTest` scrapes each job's `lume_job_interval_seconds` from
  its cron's default. A test runs a job itself, on its target, past the
  lock: two runs in one test would otherwise fall inside the lock's minimum.
- `TestStreamClient` opens a real stream in a web test, with a session's cookie, and reads its
  messages: `next()` waits up to a second for one, and `nothingWithin(duration)` checks none came. The
  streams' tests use it: a commit sends a `change`, a rollback sends nothing, and a stream closes when `Streams` stops, in a context of its own, so stopping `Streams` doesn't stop it for every other web test; the
  timeout's test sets `lume.streams.timeout` short.
- `ChangeHistoryTest`, against the test database: `erase` deletes the change rows of deleted rows in
  the current account, those the deleting command wrote included, and no other account's; and the
  function refuses, deleting nothing, outside an account, outside a command, for a table the trigger
  isn't attached to or a name without its schema, for `platform.command` and
  `platform.command_change`, and for an id whose row still exists, in any account; temporary tables
  named `pg_trigger`, `pg_class` and `pg_namespace` don't fool its check; it refuses, without
  reading it, a temporary table of `lume_app`'s carrying the trigger, whose policy calls a function
  of its own; and `erase` refuses without a transaction to join.
