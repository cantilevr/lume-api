# Streams

How an account's events reach the devices watching it. The pattern is in `patterns/live-updates.md`.

```mermaid
classDiagram
  class Streams {
    +open(account, person) SseEmitter
    +deliver(event AccountEvent)
    +heartbeat()
  }
  class StreamController {
    +stream(accountId) SseEmitter
  }
  class Subject {
    +String kind
    +UUID id
  }
  StreamController ..> Dispatcher : OpenStream
  StreamController ..> Streams : open
  EventPublisher ..> Streams : after commit, deliver
  AccountEvent --> Subject
```

- **Every `AccountEvent` goes to its account's streams,** after its transaction commits. A
  transaction that rolls back sends nothing. Modules never touch the streams themselves.
- **`EventPublisher.publish` hands it over:** for an `AccountEvent`, it adds an after-commit hook to
  the transaction that calls `Streams.deliver`. It isn't a listener, so the event registry stores and
  retries nothing for the streams: a message is only a prompt to refetch, and one sent an hour late,
  or from another pod, would be worth nothing.
- **Each `AccountEvent` names the resource it changed** with `subject`, a `Subject(kind, id)`:
  `ImportFinished` is `Subject("import", import)`. The module is the event's module. Together they
  are the message: the event's own name never leaves the API.
- **Every stream open on an account gets every event of that account.** A message names what
  changed, never the data: the app refetches it with an ordinary query, so permissions, products and
  language are checked for that device. Floor can narrow streams to a venue.
- **`Streams`** keeps the open streams by account, in memory, on this copy of the API. Every 30
  seconds it sends a comment line (`: ping`), since Cloudflare closes connections idle for 100
  seconds.
- **Opening a stream goes through the dispatcher,** as `account`'s `OpenStream` query, with
  `account:stream:open`, so the actor, the membership and a closed account are checked like any other
  read. The controller then registers the `SseEmitter`. A stream is no product's, so there's no
  product check.
- **A stream closes after 30 minutes,** the `SseEmitter`'s timeout. The browser reconnects 3 seconds
  later, through authentication and `OpenStream` again, so a removed member or an ended session stops
  getting messages within 30 minutes. A message holds no data, so that half hour leaks only which
  resource changed.
- **`Streams` stops first on shutdown.** It's a `SmartLifecycle` that stops before the web server and
  completes every open emitter, since Spring's graceful shutdown waits for requests in progress and a
  stream never ends on its own. The browsers reconnect to the new copy and refetch.
- **Authentication** is the session cookie, as for every Console request: Console and the API are
  both on `lumeserve.com`, so the `SameSite=Lax` cookie is sent, and `EventSource` sends it with
  `withCredentials`, which CORS allows from `console.lumeserve.com`. Phone apps will send `Bearer`,
  through a native SSE client, with the Floor release.

## On the wire

`GET /accounts/{accountId}/stream`, answered with `text/event-stream`:

```
retry: 3000

event: change
data: {"module":"cellar","kind":"import","id":"0193..."}

: ping
```

- **One event type, `change`,** naming what changed by module, kind and id. The app maps `module` and
  `kind` to the queries to invalidate; only the queries a screen is showing refetch, and the screen
  keeps showing what it has until the new data arrives.
- **No `id:` field.** Past messages aren't replayed, so `Last-Event-ID` would carry nothing. After a
  reconnect, the app refetches what it's showing.
- `retry: 3000` has the browser reconnect 3 seconds after a drop.
