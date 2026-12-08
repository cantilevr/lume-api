# identity: jobs

```mermaid
classDiagram
  class DeadLinkSweep {
    <<job>>
    +run() Int? daily
  }
  class EndedSessionSweep {
    <<job>>
    +run() Int? daily
  }
  DeadLinkSweep ..> Dispatcher : DeleteDeadLinks
  EndedSessionSweep ..> Dispatcher : DeleteEndedSessions
```

| Job | Runs | Sends |
|---|---|---|
| `DeadLinkSweep` | Daily at 03:45 UTC (`lume.links.sweep-dead-cron`), holding `sweep-dead-links`, as the `SystemActor` | [`DeleteDeadLinks`](use-cases/delete-dead-links.md), once |
| `EndedSessionSweep` | Daily at 04:00 UTC (`lume.sessions.sweep-ended-cron`), holding `sweep-ended-sessions`, as the `SystemActor` | [`DeleteEndedSessions`](use-cases/delete-ended-sessions.md), once |

Both run outside any account, so neither goes account by account. Each returns its command's count,
for the job's line.
