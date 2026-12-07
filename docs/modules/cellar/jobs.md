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
  UnusedCellarFileSweep ..> AccountDirectory : openAccountsWith(cellar)
  UnusedCellarFileSweep ..> Dispatcher : SweepUnusedFiles, per account
  FinishedImportCleanup ..> AccountDirectory : openAccountsWith(cellar)
  FinishedImportCleanup ..> Dispatcher : DeleteFinishedImports, per account
```

| Job | Runs | Sends |
|---|---|---|
| `UnusedCellarFileSweep` | Daily at 04:45 UTC, holding the lock `sweep-unused-cellar-files`, as the `SystemActor` | `SweepUnusedFiles`, once per open account with Cellar on, in turn |
| `FinishedImportCleanup` | Daily at 05:00 UTC, holding the lock `delete-finished-imports`, as the `SystemActor` | `DeleteFinishedImports`, once per open account with Cellar on, in turn |

- Both work like `account`'s logo sweep: each command is claimed under its account with a fresh
  command id, and a command that fails fails the run; the accounts after it wait for the next day.
- Both are a product's use cases, so they go only through the accounts with Cellar on, and the
  dispatcher never refuses them. An account with Cellar off keeps its files and imports until it's
  on again.
- `SweepUnusedFiles` deletes the files under `cellar`'s public and private prefixes that are neither a wine's sheet nor a
  running import's file, written a day or more ago. A finished import's files go the next day.
- `DeleteFinishedImports` deletes the imports that finished 30 days ago or more, returning how many.
  Their change rows stay until the command log's 90 days, since an import holds no personal data
  (see `patterns/retention.md`). It also fails, as `UNREADABLE`, an import still running an hour after
  it started, such as one whose account turned Cellar off before it ran.
