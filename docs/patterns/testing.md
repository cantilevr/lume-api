# Testing

What the API's tests are, how they're written, and what holds them.

## Kinds of tests

| Kind | Tests | Against |
|---|---|---|
| Domain | An entity's or value type's rules | Plain objects, no Spring |
| Use case | One use case, sent through the dispatcher as a given actor | The real Spring context and Postgres; outside services faked |
| Web | One endpoint's mapping: path, JSON in and out, status, the problem body | The real Spring context, through HTTP |
| Adapter | One outside service's adapter, its real requests and answers | A stand-in for the service: WireMock for an HTTP API, S3Mock (`adobe/s3mock`) for S3 storage, Mailpit (`axllent/mailpit`) for SMTP |
| Database | The checks in `tenancy.md`: policies, views, functions | The migrated database |
| Architecture | Konsist's rules, over the code and over the tests, and Spring Modulith's check that modules use each other only through their `Api` and events | The compiled code |

Use case tests carry the weight. Web tests stay thin.

Two tasks run them, split by what a test starts:

| Task | Runs |
|---|---|
| `./gradlew test` | Tests that start no Spring context, container or WireMock: the domain and architecture tests, and any other test over plain objects. It needs no Docker |
| `./gradlew integrationTest` | Tests that start one: use case, web, adapter and database tests, and a test that uses `ApplicationContextRunner` |

An integration test's class is marked `@IntegrationTest`, which carries the JUnit tag both tasks
filter on, so every test runs in exactly one of them. The mark is inherited: a class that extends
`UseCaseTest`, `WebTest` or `McpTest` has it already. A Konsist rule over the tests fails a test class
whose file imports Spring's test contexts, Testcontainers, WireMock, `TestDatabase` or `TestPostgres`
without the mark, its own or inherited. It reads each file's own imports, so a helper elsewhere that
starts one is review's.

A WireMock stand-in listens on `127.0.0.1` (`bindAddress`), not on every address: on its own
random port, another process on the machine can be listening on `127.0.0.1`, and a connection to
loopback reaches that one instead.

## Writing a test

- JUnit 6 and Spring's test support, with Kotest's assertions.
- A test's name is a sentence: ``fun `a link can't be used twice`()``. Its body has three parts,
  marked `// given`, `// when` and `// then`.
- Shared setup comes from builders that return what they make: `anAccount()`, `aPerson()`,
  `anOwner(account)`. The machinery's fixtures live in `platform`; each module's builders and fakes
  live in that module's (see `modules/platform/testing/testing.md`).
- Builders make their data with the domain's own factories and save it through the module's
  repository, in a transaction in its account. The domain's rules apply, and nothing else comes with
  it: no events, log entries or emails.
- A use case test sends as an actor: `send(command, by = owner.actor)`, `ask(query, by = owner.actor)`.
  The admin and anonymous actors are used as they are: `by = AdminActor`. (`as` is a Kotlin keyword.)
- A web test signs in per request: `.headers(signedIn.signedIn(owner))`, with `SessionBuilder` injected as `signedIn`, a real session's cookie.
- Not used: `@Sql` scripts, and identity annotations such as `@WithMockUser`. Both fix data when the
  code is compiled, which clashes with fresh ids and parallel runs.
- Database and architecture tests aren't scenarios; each is named as the rule it checks. A rule's own
  test runs it over fixture `.kt` files under `src/test/resources/architecture/`, which the rules over
  the tests leave out.

## The database

- Postgres from Testcontainers, at the managed database's major version, started once per run.
  Migrations run on each Spring context's start, and only the first changes anything. They run as
  `lume_owner`; tests connect as `lume_app`, so the policies apply.
- Each test makes its own world: its own accounts and people, fresh ids, random emails. Nothing is
  deleted between tests, and tests run in parallel, classes and their methods alike
  (`junit-platform.properties`). Row-level security keeps them apart.
- A test of something that spans accounts, such as listing them or a job's sweep, checks only its
  own rows. A test that must count everything of a kind, such as the accounts' total or the stuck
  events' gauge, is `@Isolated`, since other tests add to it.

## Outside services, time and listeners

- Ports to outside services are faked in use case tests: `FakeEmailSender` keeps what was sent,
  `FakeFileStore` keeps files in memory. A test looks up its own recipient or key.
- `TestClock` replaces the clock. A test that moves it is marked `@Isolated`, so it runs alone.
- A test that reads captured output (Spring Boot's `OutputCaptureExtension`) is `@Isolated` too: the
  capture swaps the JVM's one `System.out`, so it would see other tests' lines.
- A test that reads Sentry's events (`SentryEvents`) is `@Isolated` too: Sentry's hub is the JVM's
  one, and a context starting beside it sets it up again.
- A test that attaches a Logback `ListAppender` is `@Isolated` too: loggers are the JVM's.
- A Konsist rule over the tests fails a test class that moves `TestClock`, reads captured output,
  reads Sentry's events or attaches a `ListAppender` without `@Isolated` on itself or a class it's
  nested in. It reads each class's own text, so a helper elsewhere that moves the clock is review's.
- Ids stay random; tests read them from results.
- No job runs on its own schedule: the tests set every job's cron to `-`, and a job's test runs it
  itself (see `modules/platform/jobs/jobs.md`).
- A test that expects a listener to act waits for what the listener does to the test's own data,
  with `eventually` (Awaitility). No sleeps. Not Spring Modulith's `Scenario`: its `publish` skips
  `EventPublisher`'s header, and waiting for an event by type would match other tests' events.

## What a use case's tests cover

Only the use case's own behaviour:

| Case | Checks |
|---|---|
| It works, once per variation in its "What it does" | The result; what it wrote, read back through the module's own queries; the events it published |
| Each failure condition decided inside the use case (its service, the domain, the database) | One test per condition, named after it |
| Undo, for undoable commands | Undoing restores what it changed |

- A use case doc's Refusals table has one row per condition, and review checks that each row, and
  each variation, has its test.
- A field's rules are tested once, in the domain tests of its value type. Each endpoint has one web
  test showing an invalid field answered 422, with the field.
- The machinery is tested once, in `platform`, against a small fake module in its test sources: the
  dispatcher, claims and idempotency, the permission and product gates, row-level security, the
  command log, event delivery, and jobs.

## The contract

- The OpenAPI spec is committed as two files, `openapi.json` (the public group) and
  `openapi-admin.json` (the admin group; see `modules/platform/web/openapi.md`). A test fails if
  either generated spec differs, so every change to the contract shows in the pull request.
  `./gradlew integrationTest -PwriteOpenApi` writes both over them.
- The MCP tools' schemas are committed as `mcp-tools.json`, beside the spec, and the fixtures' as
  `src/test/resources/mcp-tools.json` (see `modules/platform/mcp/mcp.md`, Schemas). A test fails if
  either differs from what the code generates; `./gradlew integrationTest -PwriteMcpTools`
  writes both over them.
- The jOOQ classes are committed too (see `modules/platform/persistence/persistence.md`). A test
  fails if what the migrations generate differs, so a schema change shows in the pull request as
  both its migration and its classes. `./gradlew integrationTest -PwriteJooq` writes the
  generated classes over them.
- CI compares each spec file, using `oasdiff`, with the file of the same name on the latest GitHub
  release, and comments the version merging would release, the larger of the two bumps (doc-6,
  Versions; `scripts/version.sh`), and which clients it would publish (`scripts/clients.sh`; see
  `modules/platform/web/openapi.md`, "Publishing"). A file the latest release doesn't have yet counts
  as a change. Each release stores both files. It fails on a breaking change. A deliberate one, such as removing an endpoint no app version calls any more (see
  `requests.md`), goes through with the `breaking-change` label on the pull request, and is a major
  version.
- When an integration branch rebases onto `main`, its head has no release, and nothing merges to make
  one. `release.yml` is then run by hand (Actions, "release", "Run workflow"; or
  `gh workflow run release.yml -f branch=<integration branch>`). It takes only an integration branch
  that exists (`<a>/<b>`, not a task branch, a Renovate branch, a tag or a commit), resolves its head
  once, and releases that commit as a merge into the branch would: the version from the same
  comparison with the latest release, the image, the release with both spec files, the clients, and
  the version recorded in `lume-infra` under the head commit's subject, the last merged pull request's
  title. Its release notes
  read `Rebuild of <branch> at <short sha> (<bump>)`. A major needs the run's `major` input, as a
  merge needs the label, and it refuses without it. It refuses a head that already carries a release
  tag. Each refusal comes before anything is built. Once the head is tagged, dispatching again is
  refused. Tagging is the release job's last step (`gh release create`), and the clients and record
  jobs, which run after it, hold no refusal: when either fails, "Re-run failed jobs" on that run
  re-runs only the failed one, at the same version and commit. If `gh release create` itself fails
  after making the tag, delete that release and its tag, then dispatch again.

## Running

- `./gradlew check` runs all the API's tests, locally and in CI. CI runs `./gradlew test` as its own
  step first, so a failure there stops it early. Both need the emails built first (`pnpm --dir emails
  install`, then `pnpm --dir emails build`; see `modules/notification/emails.md`); only `check` needs
  Docker, for the integration tests.
- `test` takes every `.kt` file under `src` as an input, since Konsist reads the sources: a change
  that compiles to the same classes still runs it.
- The integration tests run in one JVM with a 1 GB heap (`maxHeapSize` on `integrationTest`), since
  Spring keeps up to 32 test contexts it has started, each with its own connection pool, for the
  whole run.
- Gradle and the Kotlin compiler run with a 2 GB heap each (`gradle.properties`): with Gradle's
  defaults, compiling the tests ran out of memory in CI.
- Spring never pauses a test context it keeps (`spring.test.context.cache.pause=never`, in the
  tests' `spring.properties`). Pausing stops a web test's server, and resuming starts it on another
  port, while a test running in parallel may still be calling the old one.
- `pnpm --dir clients check` builds the clients and runs theirs (after `pnpm --dir clients install`;
  see `modules/platform/web/openapi.md`, "The clients"). CI then packs each client, as publishing
  would, without publishing it.
- CI builds the arm64 image, the one production runs, and `scripts/check-image.sh lume-api:arm64
  arm64` starts it, on an arm64 runner, against a fresh Postgres and waits for its readiness to be
  `UP`. Releases build the same arm64 image, and no other.
- Every pull request runs all of these on GitHub Actions, and merging needs every check green.
- No retries. A flaky test is a bug, fixed or removed the same day.
