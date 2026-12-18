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
  class AgentSweep {
    <<job>>
    +run() daily
  }
  DeadLinkSweep ..> Dispatcher : DeleteDeadLinks
  EndedSessionSweep ..> Dispatcher : DeleteEndedSessions
  AgentSweep ..> Dispatcher : DeleteDeadAgentData, once
  AgentSweep ..> AccountDirectory : openAccounts()
  AgentSweep ..> Dispatcher : DeleteEndedConnections, per account
```

| Job | Runs | Sends |
|---|---|---|
| `DeadLinkSweep` | Daily at 03:45 UTC (`lume.links.sweep-dead-cron`), holding `sweep-dead-links`, as the `SystemActor` | [`DeleteDeadLinks`](use-cases/delete-dead-links.md), once |
| `EndedSessionSweep` | Daily at 04:00 UTC (`lume.sessions.sweep-ended-cron`), holding `sweep-ended-sessions`, as the `SystemActor` | [`DeleteEndedSessions`](use-cases/delete-ended-sessions.md), once |

| `AgentSweep` | Daily at 05:00 UTC (`lume.agents.sweep-cron`), holding `sweep-agents`, as the `SystemActor` | [`DeleteDeadAgentData`](use-cases/delete-dead-agent-data.md), once; then [`DeleteEndedConnections`](use-cases/delete-ended-connections.md), once per open account, in turn |

The link and session sweeps run outside any account, so neither goes account by account. Each returns
its command's count, for the job's line.

`AgentSweep` first deletes what belongs to no account (dead authorizations, expired tokens, unused
clients) in one command outside any account, then goes account by account for connections, which are
customer rows: each `DeleteEndedConnections` is claimed under its account with a fresh command id, as
`account`'s logo sweep's are, and a command that fails fails the run; the accounts after it wait for
the next day. Its line's `count` is the sum.
