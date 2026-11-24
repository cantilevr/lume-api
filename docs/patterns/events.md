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
  `SignInLinkRequested`, is an `Event`. Every event holds a header, followed by its own ids:

  ```kotlin
  data class ProductTurnedOn(
      override val header: AccountEventHeader,
      val product: Product,
  ) : AccountEvent
  ```

  An `AccountEvent`'s header:

  | Header field | For |
  |---|---|
  | `accountId` | The listener's transaction and policies |
  | `venueId`, when it happened in a venue | The same, for venue data |
  | `actor` | The listener's command is logged with the actor who caused it |
  | `commandId` | The command that published it, recorded as the cause of the listener's command |
  | `occurredAt` | When that command happened, as in its log entry: for a command made offline, when it was made, not when it arrived. The listener's command takes it as its own |

  An `Event`'s header holds only `actor` and `occurredAt`. A listener's command for it has no account,
  so it is neither claimed nor logged.

- Events carry ids only, never secrets or personal data. A listener that needs a name or an email
  reads it through the owning module's `Api`, and so always gets the current value.

## Publishing

- An event is published by a `@Transactional` service, inside its transaction, through the
  `EventPublisher` port, which fills in the header from the running command:
  `events.publish { header -> ProductTurnedOn(header, product) }`.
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
    Note over Reg: after 10 failures, reported as an error
  end
```

- After the commit, each listener runs on its own. A listener is an adapter in `adapter/event/` that
  sends a command through the `Dispatcher`. That command's id comes from the event and the listener,
  so an event delivered twice runs it once. A listener's failure never touches the change that caused
  it.
- A failed delivery is retried after 1 minute, then 2, 4, 8 and so on, capped at once an hour, until
  it succeeds. After 10 failures it's reported as an error. Each delivery is retried on its own, so a
  stuck one holds nothing else back.
- Listeners never rely on the order events arrive in. A listener that needs the current state reads
  it through the owning module's `Api`.
- Delivered events are kept. How long is in `retention.md`.
