# cellar: jobs

```mermaid
classDiagram
  class UnusedCellarFileSweep {
    <<job>>
    +run() daily
  }
  class FinishedImportCleanup {
    <<job>>
    +run() daily
  }
  UnusedCellarFileSweep ..> AccountDirectory : the open accounts
  UnusedCellarFileSweep ..> Dispatcher : SweepUnusedFiles, per account
  FinishedImportCleanup ..> AccountDirectory : the open accounts
  FinishedImportCleanup ..> Dispatcher : DeleteFinishedImports, per account
```

| Job | Runs | Sends |
|---|---|---|
| `UnusedCellarFileSweep` | Daily at 04:45 UTC, holding the lock `sweep-unused-cellar-files`, as the `SystemActor` | `SweepUnusedFiles`, once per open account, in turn |
| `FinishedImportCleanup` | Daily at 05:00 UTC, holding the lock `delete-finished-imports`, as the `SystemActor` | `DeleteFinishedImports`, once per open account, in turn |

- Both work like `account`'s logo sweep: each command is claimed under its account with a fresh
  command id, and a command that fails fails the run; the accounts after it wait for the next day.
- Both are a product's use cases, so the dispatcher skips an account with Cellar off quietly. Its
  files and imports wait until Cellar is on again.
- `SweepUnusedFiles` deletes the files under `cellar`'s prefix that are neither a wine's sheet nor a
  running import's file, written a day or more ago. A finished import's files go the next day.
- `DeleteFinishedImports` deletes the imports that finished 30 days ago or more, returning how many,
  and every change row about them, in the same transaction (see `patterns/retention.md`).
