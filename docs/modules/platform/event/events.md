# Events

```mermaid
classDiagram
  class EventHeader {
    +EventId eventId
    +Actor actor
    +Instant occurredAt
    +AccountId? accountId
    +CommandId? commandId
    +String traceparent
  }
  class Event {
    <<interface>>
    +EventHeader header
  }
  class AccountEvent {
    <<interface>>
  }
  Event <|-- AccountEvent
  class EventPublisher {
    <<interface>>
    +header() EventHeader
    +publish(event)
  }
  class ModulithEventPublisher
  ModulithEventPublisher ..|> EventPublisher
  class Listening {
    +handle(event, listener, block)
  }
  class EventRetryJob
  EventPublisher ..> CurrentCall : builds the header from it
  Listening ..> CurrentCall : fills it from the header
```

- An `AccountEvent` checks when it's made that its header has an account and a command.
- `Listening` binds the call with the `SystemActor` as its actor, checked by the dispatcher, and the
  event's actor as `causedBy`, which the command log and new events' headers use.
- `Listening` sets `CurrentCall` from the event's header, with the listener's command id: a UUIDv5
  derived from the event's id and the listener's name. A redelivery to the same listener is then a
  retry, each listener gets its own id, and two events from one command get two.
- `Listening` counts as delivered a command answered `command.already_done`, a stored refusal or
  `command.id_reused`: the command for that event was already handled, and retrying would get the
  same answer forever. A refusal is logged as a warning when it first happens, since no one sees a
  listener's refusal otherwise; a replay of it isn't logged.
- A listener holds no transaction of its own: its command's claim commits on its own, and its
  service opens the writing transaction (see `command/command-log.md`). A listener isn't
  `@ApplicationModuleListener`, which opens one.
- `EventRetryJob` hands out undelivered events that are due, 1, 2, 4... minutes apart, capped hourly,
  reporting after 10 failures.
