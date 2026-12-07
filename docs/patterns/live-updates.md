# Live updates

How devices see changes as they happen.

- Devices get changes live through Server-Sent Events, fed by events after they commit: every
  `AccountEvent` goes to its account's streams. Modules never touch the streams themselves.
- A stream sends notices, never data: what changed, by module, kind and id. The app refetches it with
  an ordinary query, so permissions and products are checked as for any read.
- After every reconnect, whether the connection dropped, the stream reached its 30 minutes, or a
  deploy closed it, the app refetches its screen: past notices are not stored or replayed.
```mermaid
sequenceDiagram
  autonumber
  participant P as A device
  participant API
  participant F as Another device
  P->>API: a command: table 12 is occupied
  API->>API: commit, then the event
  API-)F: a notice on the stream: floor, table, its id
  F->>API: a query for that table, through the dispatcher
  API-->>F: the table, as this device may see it
  Note over F,API: after a dropped connection, the device refetches its screen
```

- A device opens one stream per account, `GET /accounts/{accountId}/stream`, with its session
  cookie. How it works is in `modules/platform/live/streams.md`.
- **Streams live in memory, on one copy of the API.** An event reaches the streams open on the copy
  that committed it. With one replica that's every stream, except during a deploy, when the old and
  new copies overlap. A deploy closes the old copy's streams first, and the refetch on reconnect
  catches what they missed; only a change the old copy commits after the device has reconnected and
  refetched is missed. Since a notice only prompts a refetch, the cost is a screen that updates at
  the next action or reload. A second replica needs events shared between copies first.
