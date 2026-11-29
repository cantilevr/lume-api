# Jobs and the clock

```mermaid
classDiagram
  class Jobs {
    +run(name, block)
  }
  class AccountDirectory {
    <<interface>>
    +openAccounts() List~AccountId~
  }
  class ClockConfig {
    +clock() Clock
  }
  Jobs ..> CurrentCall : sets SystemActor and now
  Jobs ..> AccountDirectory : implemented by account
```

- A job is a method in a module's `adapter/job/`, with `@Scheduled` and ShedLock's
  `@SchedulerLock`. Its body runs inside `jobs.run(name) { ... }`, where `name` is its lock's name, and
  sends commands through the dispatcher. A name no `@SchedulerLock` has fails the run before it
  starts, so the job's own test catches the mistake.
- `jobs.run` binds `CurrentCall` around the body: `SystemActor`, no command id, and the clock's now
  as `occurredAt`. The body's commands are checked like anyone's, so System needs each one's
  permission.
- `JobsConfig` turns on scheduling and ShedLock. Locks live in `platform.shedlock` and are timed by
  the database's clock, so the pods' clocks don't matter. ShedLock writes those times in UTC with no
  zone, so every connection is set to UTC (`connection-init-sql` in `application.yaml`), whatever the
  JVM's zone. A lock is held at most 10 minutes, if its run dies, and at least 1 minute, so a second
  pod firing on the same schedule skips the run even when the first finishes at once. A job can set
  its own times on `@SchedulerLock`; one that runs every minute sets a shorter `lockAtLeastFor`, or a
  little drift between the pods skips its runs.
- `ClockConfig` is the one place the real clock is made; tests replace it with `TestClock`.
- Until `account` provides it, `platform`'s `NoAccountDirectory` answers no open accounts, a bean only
  when no module declares its own. It's declared in `JobsDefaults`, an auto-configuration, as
  `SecurityDefaults` declares the gates.

| Job | Lives in | Runs | Does |
|---|---|---|---|
| Delete dead links | `identity` | Daily | Links used, cancelled or expired over a day ago |
| Delete ended sessions | `identity` | Daily | Sessions ended over 30 days ago |
| Clear results | `platform` | Hourly | Command results over 24 hours old, and claims left running over an hour with nothing written, account by account |
| Retry events | `platform` | Every minute | Undelivered events that are due |
| Delete delivered events | `platform` | Daily | Events delivered over 90 days ago |
| Delete unused files | `account` | Daily | Logos no account points to, for over a day |
