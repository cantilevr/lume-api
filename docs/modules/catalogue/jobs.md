# catalogue: jobs

```mermaid
classDiagram
  class UnusedPhotoSweep {
    <<job>>
    +run() daily
  }
  UnusedPhotoSweep ..> AccountDirectory : the open accounts
  UnusedPhotoSweep ..> Dispatcher : SweepUnusedPhotos, per account
```

| Job | Runs | Sends |
|---|---|---|
| `UnusedPhotoSweep` | Daily at 04:30 UTC, after `account`'s logo sweep, holding the lock `sweep-unused-photos`, as the `SystemActor` | `SweepUnusedPhotos`, once per open account, in turn |

- It works like `account`'s logo sweep: each command is claimed under its account with a fresh
  command id, and a command that fails fails the run; the accounts after it wait for the next day.
- `catalogue` is a base module, so it sweeps every open account, Cellar on or off.
