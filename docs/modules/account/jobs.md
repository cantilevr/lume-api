# account: jobs

```mermaid
classDiagram
  class UnusedLogoSweep {
    <<job>>
    +run() daily
  }
  UnusedLogoSweep ..> AccountDirectory : the open accounts
  UnusedLogoSweep ..> Dispatcher : SweepUnusedLogos, per account
```

| Job | Runs | Sends |
|---|---|---|
| `UnusedLogoSweep` | Daily at 04:15 UTC (`lume.logos.sweep-unused-cron`), after identity's sweeps, holding the lock `sweep-unused-logos`, as the `SystemActor` | [`SweepUnusedLogos`](use-cases/sweep-unused-logos.md), once per open account, in turn |

- Each command is claimed under its account with a fresh command id, so a run that completes logs
  one `account:logos:sweep` per account, deleted with the rest after 90 days.
- A command that fails, such as R2 not answering, fails the run, which `Jobs` logs as an ERROR. The
  accounts after it wait for the next day's run, which sweeps every account again.
