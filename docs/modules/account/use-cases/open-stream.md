# Open the stream

## What it does

Console opens the account's stream, to hear what changes in it as it happens: every account event,
as `{module, kind, id}`, which Console refetches (see `patterns/live-updates.md` and
`platform/live/streams.md`). The stream closes after 30 minutes, or when the API stops, and Console
reconnects.

## Who

`account:stream:open`, held by `OWNER`, and by every role that comes later.

## The endpoint

`GET /accounts/{accountId}/stream`, with the session cookie, answered with `text/event-stream`:
`retry: 3000`, then `change` events, and `: ping` every 30 seconds.

## The query

`OpenStream.Query : Query<StreamGrant>, ForAccount`. It checks nothing more than the dispatcher does,
and answers the account and the person, for the controller to register the stream with `Streams`. It
isn't a product's, so there's no product check.

```mermaid
classDiagram
  class OpenStream {
    <<QueryUseCase>>
    +permission STREAM_OPEN
    +execute(Query) StreamGrant
  }
  class OpenStream_Query {
    +AccountId account
  }
  class StreamGrant {
    +AccountId account
    +PersonId person
  }
  OpenStream ..> OpenStream_Query
  OpenStream ..> StreamGrant
```

## Refusals

| Status | Code | When |
|---|---|---|
| 401 | `auth.required` | No session, or one that ended |
| 403 | From the machinery | The person isn't a member of the account |
| 503 | `server.unavailable` | This copy of the API is stopping; the browser reconnects to another |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AccountController
  participant D as Dispatcher
  participant UC as OpenStream
  participant St as Streams
  C->>Ctl: GET /accounts/[accountId]/stream, EventSource withCredentials
  Ctl->>D: ask(OpenStream.Query)
  D->>D: account:stream:open, never claimed
  D->>UC: execute(query)
  UC-->>Ctl: StreamGrant
  Ctl->>St: open(account, person): an SseEmitter, timing out after 30 minutes
  St-->>C: 200 text/event-stream, retry: 3000
  loop every 30 seconds
    St-)C: : ping
  end
```
