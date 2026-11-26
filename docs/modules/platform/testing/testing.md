# Test fixtures

`platform`'s part of the test fixtures: the machinery's. Each module's builders and fakes live in that
module's own: `anAccount()` in `account`; `aPerson()`, `anOwner(account)`, `aMember(account, role)`,
`anAdmin()`, `anonymous()` and `signedIn(person)` in `identity`; `FakeEmailSender` in `notification`.

```mermaid
classDiagram
  class TestDatabase {
    <<TestConfiguration>>
    +postgres() PostgreSQLContainer
  }
  class UseCaseTest {
    <<abstract>>
    +send(command, as Actor) R
    +ask(query, as Actor) R
  }
  class WebTest {
    <<abstract>>
    +client RestTestClient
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
    test_thing table, with account_id
    TestEvent, TestListener
  }
```

- `TestDatabase` starts one Postgres container per run, at the managed database's major version,
  and hands it to Spring through `@ServiceConnection`. Migrations run once.
- `UseCaseTest` starts the Spring context. `send` and `ask` bind `CurrentCall` to the given actor,
  as `CallFilter` would, and go through the real dispatcher.
- `WebTest` starts the context with its HTTP layer, for the endpoint tests, through `RestTestClient`.
- `attempt` runs a block and returns its result or its refusal. `refusalCode` reads the refusal's
  code, for `then` checks.
- `TestClock` replaces `ClockConfig`'s clock. Tests that call `advance` or `set` are `@Isolated`.
- `FakeFileStore` keeps files in a map; a test finds its own by key.
- `TestModule` is a module that exists only in `platform`'s test sources, with its own migration. The
  machinery's tests run against it: the dispatcher, claims and idempotency, the gates, row-level
  security, the command log, and event delivery.
