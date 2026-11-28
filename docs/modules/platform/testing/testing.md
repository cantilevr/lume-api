# Test fixtures

`platform`'s part of the test fixtures: the machinery's. Each module's builders and fakes live in
that module's own: `anAccount()` in `account`; `aPerson()`, `anOwner(account)` and `signedIn(person)`
in `identity`; `FakeEmailSender` in `notification`.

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
  class UseCaseTest {
    <<abstract>>
    +send(command, as Actor) R
    +ask(query, as Actor) R
  }
  class WebTest {
    <<abstract>>
    #client RestTestClient
  }
  class Attempt {
    +attempt(block)$ Result~R~
    +refusalCode(result)$ String
  }
  class TestClock {
    +now() Instant
    +advance(by Duration)
    +set(to Instant)
  }
  class FakeFileStore {
    +files Map~FileKey, StoredFile~
  }
  UseCaseTest ..> TestDatabase
  WebTest ..> TestDatabase
  UseCaseTest ..> Dispatcher : sends with CurrentCall bound to the actor
  TestClock --|> Clock
  FakeFileStore ..|> FileStore
  class TestModule {
    <<test sources>>
    TestCommand, TestQuery
    TestUseCase, TestQueryUseCase
    widget table, with account_id
    TestEvent, TestListener
  }
```

- `WebTest` is in `platform.testing`; `TestDatabase` and the other fixtures in
  `platform.testing.fixtures`.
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
- `UseCaseTest` starts the Spring context. `send` and `ask` bind `CurrentCall` to the given actor,
  as `CallFilter` would, and go through the real dispatcher.
- `WebTest` starts the context with its HTTP layer, for the endpoint tests, through `RestTestClient`.
  Each test takes the client in its constructor and passes it on: `class HealthTest(client:
  RestTestClient) : WebTest(client)`.
- `attempt` runs a block and returns its result or its refusal. `refusalCode` reads the refusal's
  code, for `then` checks.
- `TestClock` replaces `ClockConfig`'s clock. Tests that call `advance` or `set` are `@Isolated`.
- `FakeFileStore` keeps files in a map; a test finds its own by key.
- `TestModule` is a module that exists only in `platform`'s test sources, in
  `platform.testing.fixtures.module`,
  with its own migration, run into the `test_module` schema by `TestModuleMigration`, through
  `Migrations` like any module's. The
  machinery's tests run against it: the dispatcher, claims and idempotency, the gates, row-level
  security, the command log, and event delivery.
