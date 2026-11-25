# identity: jobs

```mermaid
classDiagram
  class DeadLinkSweep {
    <<job>>
    +run() daily
  }
  class EndedSessionSweep {
    <<job>>
    +run() daily
  }
  DeadLinkSweep ..> Dispatcher : DeleteDeadLinks
  EndedSessionSweep ..> Dispatcher : DeleteEndedSessions
```

| Job | Runs | Sends |
|---|---|---|
| `DeadLinkSweep` | Daily, holding its lock, as the `SystemActor` | [`DeleteDeadLinks`](use-cases/delete-dead-links.md), once |
| `EndedSessionSweep` | Daily, holding its lock, as the `SystemActor` | [`DeleteEndedSessions`](use-cases/delete-ended-sessions.md), once |

Both run outside any account, so neither goes account by account.
