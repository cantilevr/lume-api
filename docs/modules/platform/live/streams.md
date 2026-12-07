# Streams

How an account's events reach the devices watching it. The pattern is in `patterns/live-updates.md`.

```mermaid
classDiagram
  class Streams {
    <<SmartLifecycle>>
    +open(account, person) SseEmitter
    +deliver(event AccountEvent)
    +stop()
  }
  class StreamsSettings {
    <<lume.streams>>
    +Duration timeout
    +Duration heartbeat
  }
  Streams --> StreamsSettings
  EventPublisher ..> Streams : after commit, deliver
  AccountEvent --> Subject
  class Subject {
    +Module module
    +String kind
    +UUID id
  }
```

- **Every `AccountEvent` goes to its account's streams,** after its transaction commits. A
  transaction that rolls back sends nothing. Modules never touch the streams themselves.
- **`EventPublisher.publish` hands it over:** for an `AccountEvent`, it adds an after-commit hook to
  the transaction that calls `Streams.deliver`. It isn't a listener, so the event registry stores and
  retries nothing for the streams: a message is only a prompt to refetch, and one sent an hour late,
  or from another pod, would be worth nothing.
- **`deliver` never holds up the commit.** It only queues the message, on `Streams`' own executor,
  one virtual thread per message; writing to the streams happens there. It throws nothing back to the
  committing thread: the command has committed, and its answer must not change.
- **Each `AccountEvent` names the resource it changed** with `subject`, a `Subject(module, kind, id)`:
  `ImportFinished` is `Subject(Module.CELLAR, "import", import)`. That is the message: the event's own
  name never leaves the API.
- **Every stream open on an account gets every event of that account.** A message names what
  changed, never the data: the app refetches it with an ordinary query, so permissions, products and
  language are checked for that device. Floor can narrow streams to a venue.
- **`Streams`** keeps the open streams by account, in memory, on this copy of the API, with the
  person each belongs to, for its log lines. Every `heartbeat` (30 seconds) it sends a comment line
  (`: ping`) to every stream, from its own scheduled executor, not a `@Scheduled` job: it runs on
  every copy, holds no lock, and isn't in the jobs' table, logs or metrics. Cloudflare closes
  connections idle for 100 seconds.
- **A stream that can't be written to is dropped.** Writing to a stream whose browser has gone fails
  with an `IOException`, or an `IllegalStateException` once it's complete. Either is the browser's
  answer, not a failure: `Streams` removes that stream and counts it, as `lume.streams.closed` with
  `reason` `gone`, and logs nothing above `DEBUG`. Any other exception is a bug, logged as an
  `ERROR`, and the stream is removed.
- **Opening a stream goes through the dispatcher,** as `account`'s `OpenStream` query, with
  `account:stream:open`, so the actor and the membership are checked like any other read. Then
  `AccountController` registers the stream with `open`. A stream is no product's, so there's no
  product check.
- **A stream closes after `timeout`** (30 minutes): the emitter's `onTimeout` completes it normally,
  so no `AsyncRequestTimeoutException` reaches `ProblemHandler`. The browser reconnects 3 seconds
  later, through authentication and `OpenStream` again, so a removed member or an ended session stops
  getting messages within 30 minutes. A message holds no data, so that half hour leaks only which
  resource changed. Tests set a short `timeout`.
- **`Streams` stops first on shutdown.** It's a `SmartLifecycle` whose phase is above
  `WebServerGracefulShutdownLifecycle`'s, so it stops before the web server and completes every open
  stream: Spring's graceful shutdown waits for requests in progress, and a stream never ends on its
  own. Once stopped, `open` refuses with 503 `server.unavailable`, and the browser reconnects to the
  new copy and refetches.
- **Errors on a stream's request:**
  - A refusal before the stream opens (401, 403, 503) is answered as problem details, whatever the
    request's `Accept`: `ProblemHandler` writes `application/problem+json` for the stream's route,
    rather than a 406.
  - A browser that goes while a stream is open makes Spring throw `AsyncRequestNotUsableException` or
    a broken pipe. `ProblemHandler` answers nothing for these, since nothing can be written, and
    logs them at `DEBUG`, never to Sentry.
- **The request line** is written when the stream opens, with its 200, as `RequestBoundary` does when
  the first dispatch ends. `http.server.requests` leaves the stream's route out, since its timing
  would be the stream's life; `lume.streams.open`, a gauge, and `lume.streams.closed`, by `reason`
  (`timeout`, `gone`, `shutdown`), measure the streams instead.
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
- `retry: 3000` has the browser reconnect 3 seconds after a drop or a normal end. A browser's
  `EventSource` doesn't reconnect after an error answer (401, 403, 503, or a proxy's 502): it closes
  for good. Console reopens it itself, as its design says.
