# Events

```mermaid
classDiagram
  class EventHeader {
    +EventId eventId
    +Actor actor
    +Instant occurredAt
    +AccountId? accountId
    +CommandId? commandId
    +String? traceparent
  }
  class Event {
    <<interface>>
    +EventHeader header
  }
  class AccountEvent {
    <<abstract>>
    +Subject subject
  }
  Event <|-- AccountEvent
  class EventPublisher {
    <<interface>>
    +header() EventHeader
    +publish(event)
  }
  class ModulithEventPublisher
  ModulithEventPublisher ..|> EventPublisher
  class Listener {
    <<annotation>>
    +name String
  }
  class Listening {
    <<aspect>>
    +handle(call, listener)
  }
  class EventDeliveries {
    +attempt(listener, event) Int
    +stuck(listener) Long
    +deleteDelivered(before) Int
  }
  class EventRetryJob {
    +run() Int?
  }
  class DeleteDeliveredEvents {
    +run() Int?
  }
  class EventsConfig {
    +listeners() ThreadPoolTaskExecutor
  }
  EventPublisher ..> CurrentCall : builds the header from it
  Listening ..> Listener : wraps every method with
  Listening ..> CurrentCall : binds it from the header
  Listening ..> EventDeliveries : reads the attempt
  EventRetryJob ..> FailedEventPublications : resubmits the due ones
  DeleteDeliveredEvents ..> EventDeliveries
```

- The registry is Spring Modulith's JDBC one, in `platform.event_publication` (see
  `persistence/persistence.md`). Its schema is our migration, not Modulith's; it keeps a delivered
  event, marked `COMPLETED`, rather than deleting it; and it doesn't republish events on restart,
  since Retry events does that.
- Modulith works out the database's type by connecting at startup. `EventsConfig` declares it as
  Postgres instead, so the API starts, and answers its health check, while the database is down.
- An `AccountEvent` is an abstract class that takes its header in its constructor, and checks when
  it's made that the header has an account and a command: `data class ProductTurnedOn(override val
  header: EventHeader, ...) : AccountEvent(header)`.
- `ModulithEventPublisher.header()` takes the actor as `causedBy`, or else the call's actor; the
  account from the open transaction; the running command's id; and the current span's
  `traceparent`, none when there's no span. `publish` fails loudly outside a transaction, where an
  after-commit listener would never get the event.
- A listener is a method with `@Listener("<module>:<what it does>")`, taking the event. The
  annotation is `@Async` on the listeners' executor and an after-commit `@TransactionalEventListener`
  whose id is the name. The name is the registry's `listener_id`, the `listener` tag and log field,
  and half the seed of the listener's command id, so it never changes: a renamed listener would never
  get the events still waiting under its old name. `EventMetrics` refuses to start the API if two
  listeners share one.
- `Listening` is an aspect around every `@Listener` method. Around it, Modulith marks the delivery
  `COMPLETED` when the method returns and `FAILED` when it throws. Modulith's advisor runs outside
  `Listening`, so a delivery `Listening` counts as handled or skipped is completed.
- `Listening` continues the trace from the header's `traceparent` in a span named after the
  listener, and binds the call with the `SystemActor` as its actor, checked by the dispatcher; the
  event's actor as `causedBy`, which the command log and new events' headers use; and the event's
  command as `causedByCommand`, which the command log records as `caused_by`. Its command id is a
  UUIDv5 from the event's id and the listener's name. A redelivery to the same listener is then a
  retry, each listener gets its own id, and two events from one command get two.
- `Listening` reads the delivery's attempt from the registry: 1 the first time, one more on each
  retry.
- `Listening` counts as delivered, `skipped`, any refusal but trying later: `command.already_done`,
  a stored refusal and `command.id_reused` mean its command was already handled, `product.off`
  means the account has nothing for that product's listener to do (see `patterns/tenancy.md`), and
  any other refusal would get the same answer forever. A refusal on the first attempt is written
  as a WARN, since no one sees a listener's refusal otherwise, except `already_done`, `id_reused`
  and `product.off`. On a later attempt a refusal may be a replay, so it's written as INFO with
  its code. A fresh refusal after earlier failures is therefore INFO too.
  `TryLater`, `Unavailable` and `command.in_progress` fail the delivery, to be retried.
- A failed delivery is written as a WARN, and as an ERROR on its 10th attempt (none if that attempt
  is cut off partway), then rethrown so the
  registry marks it `FAILED`. The listeners' executor hands what's rethrown to `LoggedFailures`, which
  skips what `Listening` wrote.
- A listener holds no transaction of its own: its command's claim commits on its own, and its
  service opens the writing transaction (see `command/command-log.md`). A listener isn't
  `@ApplicationModuleListener`, which opens one.
- Listeners run on `EventsConfig`'s executor, `listeners`: 4 threads, fewer than the database's
  connections, so a burst of events can't take the ones requests need. A listener whose work is
  long, such as `cellar`'s import run, which waits minutes on the AI model, names an executor of its
  own module's with `@Listener(name, executor = ...)`, so it never holds the 4 that every other
  event waits on. On shutdown it waits up to 20
  seconds for the deliveries running.
- `EventRetryJob` resubmits, through Modulith, the `FAILED` deliveries that are due: 1, 2, 4, 8...
  minutes after the start of the last attempt, capped hourly. Modulith marks each
  `RESUBMITTED` and counts the attempt, and only one pod can resubmit a delivery. Its schedule is
  `lume.events.retry-cron`, every minute unless set.
- A delivery cut off partway, as when a pod stops, stays `PUBLISHED`, `PROCESSING` or `RESUBMITTED`.
  Modulith's staleness check, every minute on every pod, marks one that has stayed so for 5 minutes
  `FAILED`, for Retry events to pick up. The check isn't a job, so it has no `lume.job` metrics.
- `DeleteDeliveredEvents` deletes `COMPLETED` deliveries completed over 90 days ago, returning how
  many. Its schedule is `lume.events.delete-delivered-cron`, daily at 03:30 UTC unless set.

## Known limits

- Retry events reads only the 100 oldest failed deliveries before keeping the due ones, so 100 stuck
  deliveries hold back every newer retry until they clear. `lume.event.stuck` alerts on them.
- The stale check measures from publication or resubmission, so a delivery still queued or running
  after 5 minutes is delivered again. Its command's claim, then over a minute old, is taken over
  and runs again; a plain `Event`'s command has no claim. Outside calls must time out well under 5
  minutes.
- An `AccountEvent` names the resource it changed with `subject`, a `Subject(module, kind, id)`, in
  `platform.event`; the test module's `WidgetAdded` gains one too. `EventPublisher.publish` also hands it to the account's open streams after the commit, outside the
  registry (see `live/streams.md`).
