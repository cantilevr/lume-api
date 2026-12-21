# Jobs and the clock

```mermaid
classDiagram
  class Jobs {
    <<aspect>>
    +run(call, lock)
  }
  class AccountDirectory {
    <<interface>>
    +openAccounts() List~AccountId~
    +openAccountsWith(product) List~AccountId~
  }
  class ClockConfig {
    +clock() Clock
  }
  class JobInterval {
    +of(schedules, now) Duration?
  }
  Jobs ..> SchedulerLock : wraps every method with
  Jobs ..> CurrentCall : sets SystemActor and now
  Jobs ..> AccountDirectory : implemented by account
  Jobs ..> JobInterval : each job's longest gap
```

- A job is a method in a module's `adapter/job/`, with `@Scheduled` and ShedLock's
  `@SchedulerLock`. Its body is only the work: a module's job sends commands through the dispatcher;
  `platform`'s jobs keep its own tables (events, the command log) directly, since they're the
  machinery commands run on, not an account's data. The lock's name is the job's name, in its metrics
  and logs.
- `Jobs` is an aspect around every `@SchedulerLock` method. It binds `CurrentCall` around the body:
  `SystemActor`, no command id, the clock's now as `occurredAt`, and the lock's name as `job`. The body's commands are checked
  like anyone's, so System needs each one's permission. It also times the run and keeps its last
  success and its interval (see `observability/metrics.md`).
- Each run is a trace of its own and writes one line, with `actor` and `job` in its context (see
  `observability/logging.md`). A job may return how many things it handled, as `Int?`, which the line
  shows as `count`; ShedLock can't lock a method returning a primitive, since a skipped run returns
  `null`. A failed run's line is its ERROR, and the failure is rethrown. `JobsConfig` gives the
  scheduler `LoggedFailures` as its error handler, which skips a failure `Jobs` has written and logs
  any other scheduled task's, so each is reported once.
- `Jobs` runs inside ShedLock's lock, so a pod that doesn't get the lock never runs the body and
  records nothing. Both advisors' orders are in `JobsOrder`, ShedLock's `LOCK` first and `Jobs`' `RUN`
  right after it, and a test checks that ShedLock's advisor comes before `Jobs` on a job's proxy.
- A job's cron is a setting with its time as the default, `lume.<what it keeps>.<what it does>-cron`
  after its lock's name, as `retry-events` reads `lume.events.retry-cron` (see `configuration.md`).
  The tests set each to `-`, Spring's disabled cron, so no job fires on its own schedule while they
  run; a job's test runs it itself (see `patterns/testing.md`).
- When the API starts, `Jobs` refuses to start it if a `@Scheduled` method has no `@SchedulerLock`,
  since that job would run on every pod, or if a lock's name isn't a plain string: no `${...}` or
  `#{...}`, which ShedLock would expand in the lock but not in the metrics.
- `JobsConfig` turns on scheduling and ShedLock. Locks live in `platform.shedlock` and are timed by
  the database's clock, so the pods' clocks don't matter. ShedLock writes those times in UTC with no
  zone, so every connection is set to UTC (`connection-init-sql` in `application.yaml`), whatever the
  JVM's zone. A lock is held at most 10 minutes, if its run dies, and at least 1 minute, so a second
  pod firing on the same schedule skips the run even when the first finishes at once. A job can set
  its own times on `@SchedulerLock`; one that runs every minute sets a shorter `lockAtLeastFor`, or a
  little drift between the pods skips its runs.
- `ClockConfig` is the one place the real clock is made: the system clock in UTC, ticking in whole
  microseconds (see `patterns/time.md`). Tests replace it with `TestClock`.
- `account` provides `AccountDirectory`. A product's job asks `openAccountsWith(product)`, the open
  accounts with it on, ordered by id, or `openAccounts()` for housekeeping that runs whatever the
  product's state, as `cellar`'s sweeps do. A job's command isn't checked for the product, so the
  dispatcher never refuses it with `product.off`.

| Job | Lives in | Runs | Does |
|---|---|---|---|
| Delete dead links | `identity` | Daily at 03:45 UTC, `lume.links.sweep-dead-cron` | Links used, cancelled or expired over a day ago, or never issued and requested over two days ago, returning how many |
| Delete ended sessions | `identity` | Daily at 04:00 UTC, `lume.sessions.sweep-ended-cron` | Sessions ended, or expired unused, over 30 days ago, returning how many |
| Sweep OAuth data | `identity` | Daily at 05:00 UTC, `lume.oauth.sweep-cron` | Authorizations dead a day, access and rotated refresh tokens expired a day, tokens with no connection, and clients unused 90 days that no connection or kept authorization names; then, account by account, connections ended or inactive 30 days, with their tokens and change rows; returning how many (see `modules/identity/jobs.md`) |
| Delete old commands | `platform` | Daily at 03:15 UTC, `lume.commands.delete-old-cron` | Command log rows over 90 days old, with their results, account by account, returning how many. It sends no command |
| Retry events | `platform` | Every minute, `lume.events.retry-cron` | Failed deliveries that are due, returning how many (see `event/events.md`). Locked at least 30 seconds |
| Sweep limits | `platform` | Every minute, `lume.limits.sweep-cron` | The rate limits' callers not seen in two windows, from memory, returning how many (see `limits/limits.md`). Locked at least 30 seconds |
| Delete delivered events | `platform` | Daily at 03:30 UTC, `lume.events.delete-delivered-cron` | Deliveries completed over 90 days ago, returning how many |
| Sweep unused logos | `account` | Daily at 04:15 UTC, `lume.logos.sweep-unused-cron` | Logo files that aren't their account's logo and were written a day or more ago, account by account |
| Sweep unused photos | `listing` | Daily at 04:30 UTC, `lume.photos.sweep-unused-cron` | Photo files no listing points to, written a day or more ago, account by account |
| Sweep unused Cellar files | `cellar` | Daily at 04:45 UTC, `lume.cellar-files.sweep-unused-cron` | Sheets no wine points to and finished imports' files, written a day or more ago, account by account |
| Delete finished imports | `cellar` | Daily | Imports finished over 30 days ago, account by account, returning how many |
