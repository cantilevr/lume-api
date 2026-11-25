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
| `UnusedLogoSweep` | Daily, holding its lock, as the `SystemActor` | [`SweepUnusedLogos`](use-cases/sweep-unused-logos.md), once per open account |
