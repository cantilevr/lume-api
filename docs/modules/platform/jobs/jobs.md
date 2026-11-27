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
  `@SchedulerLock`. Its body runs inside `jobs.run(name) { ... }` and sends commands through the
  dispatcher.
- `ClockConfig` is the one place the real clock is made; tests replace it.
- Until `account` provides it, `platform`'s `NoAccountDirectory` answers no open accounts, a bean only
  when no module declares its own.

| Job | Lives in | Runs | Does |
|---|---|---|---|
| Delete dead links | `identity` | Daily | Links used, cancelled or expired over a day ago |
| Delete ended sessions | `identity` | Daily | Sessions ended over 30 days ago |
| Clear results | `platform` | Hourly | Command results over 24 hours old, and claims left running over an hour with nothing written, account by account |
| Retry events | `platform` | Every minute | Undelivered events that are due |
| Delete delivered events | `platform` | Daily | Events delivered over 90 days ago |
| Delete unused files | `account` | Daily | Logos no account points to, for over a day |
