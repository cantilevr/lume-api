# Events

How modules react to each other: what an event holds, and how it's published, delivered and handled.

## Changing another module, and reacting to it

- A module changes another's data through that module's `Api`, called from a service. The call joins
  the service's transaction, so a change across modules happens all at once or not at all, as when an
  invite creates the account and its owner.
- Events are for reacting afterwards: what must happen because a change happened, such as an email
  sent or stock drawn down.

## The events

- An event is a class in its module's `events/`, named in the past tense: `ProductTurnedOn`.
- An event that happens in an account is an `AccountEvent`; one outside any account, such as
  `SignInLinkRequested`, is an `Event`. `AccountEvent` is an abstract class implementing `Event`.
  Every event holds a header, followed by its own ids:

  ```kotlin
  data class ProductTurnedOn(
      override val header: EventHeader,
      val product: Product,
  ) : AccountEvent(header)
  ```

  An `AccountEvent` also names the resource it changed, its `subject`, which the account's streams
  send devices (see `live-updates.md`); both come with Cellar's Import milestone:

  ```kotlin
  data class ImportFinished(
      override val header: EventHeader,
      val import: ImportId,
  ) : AccountEvent(header) {
      override val subject = Subject(Module.CELLAR, "import", import.value)
  }
  ```

  There is one header type, `EventHeader`:

  | Header field | For |
  |---|---|
  | `eventId` | The event's own UUIDv7, made when it's made; with the listener's name, the id of the listener's command |
  | `actor` | The listener's command is logged with the actor who caused it |
  | `occurredAt` | When the command happened, as in its log entry: for a command made offline, when it was made, not when it arrived. The listener's command takes it as its own |
  | `accountId`, in an account | The listener's transaction and policies |
  | `venueId`, in a venue | The same, for venue data |
  | `commandId`, in an account | The command that published it, recorded as the cause of the listener's command |
  | `traceparent` | The listener's span continues the publishing request's trace (see `tracing.md`) |

  An `AccountEvent` checks when it's made that its header has an account and a command, and fails
  loudly if not. A listener's command for a plain `Event` has no account, so it isn't claimed; it
  still runs under the id made from the event and the listener.

- Events carry ids only, never secrets or personal data. A listener that needs a name or an email
  reads it through the owning module's `Api`, and so always gets the current value.

## Publishing

- An event is published by a `@Transactional` service, inside its transaction, through the
  `EventPublisher` port. `header()` builds the header from the running call, and `publish` takes any
  event: `events.publish(ProductTurnedOn(events.header(), product))`.
- Spring Modulith's event registry stores it in the same transaction as the change, so the change and
  its delivery are saved together.

## Delivery

```mermaid
sequenceDiagram
  autonumber
  participant S as Service
  participant DB as Postgres
  participant Reg as Event registry
  participant L as Listener
  participant D as Dispatcher
  S->>DB: the change
  S->>Reg: publish the event, stored in the same transaction
  S->>DB: commit
  Reg-)L: the event, after the commit
  L->>D: send(command), its id made from the event and the listener
  alt it succeeds
    D-->>L: the result
    L-->>Reg: delivered, kept for 90 days
  else it fails
    D-->>L: an error
    L-->>Reg: still undelivered
    loop after 1, 2, 4, 8 minutes, then hourly, until it succeeds
      Reg-)L: the event again
    end
    Note over Reg: the 10th failure is reported as an error
  end
```

- After the commit, each listener runs on its own thread. A listener is an adapter in
  `adapter/event/`: a method with `@Listener("<module>:<what it does>")` that sends a command through
  the `Dispatcher`. Its name never changes, since the events waiting for it are stored under it. That command's id comes from the event and the listener,
  so an event delivered twice runs it once: a claimed command through its claim, and one outside any
  account through its log row, which a second writing run finds already there. A listener's failure never touches the change that caused
  it.
- A failed delivery is retried after 1 minute, then 2, 4, 8 and so on, capped at once an hour, until
  it succeeds. The 10th failure is reported as an error. A delivery cut off partway, as when a pod
  stops, counts as failed after 5 minutes. Each delivery is retried on its own, so a
  stuck one holds nothing else back.
- Listeners never rely on the order events arrive in. A listener that needs the current state reads
  it through the owning module's `Api`.
- Delivered events are kept. How long is in `retention.md`.
