# Live updates

How devices see changes as they happen.

- Devices get changes live through Server-Sent Events, fed by events after they commit.
- A stream sends notices, never data: what changed, by module, kind and id. The app refetches it with
  an ordinary query, so permissions and products are checked as for any read.
- After a dropped connection, the app refetches its screen; past notices are not stored or replayed.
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

- The streams themselves (who subscribes to what) are designed with the Floor release.
