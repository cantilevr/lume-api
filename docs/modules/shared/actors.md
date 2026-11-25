# Actors and the current call

```mermaid
classDiagram
  class Actor {
    <<sealed interface>>
    +Set~Permission~ own
  }
  class AnonymousActor {
    <<object>>
  }
  class PersonActor {
    +PersonId person
  }
  class AdminActor {
    <<object>>
  }
  class SystemActor {
    <<object>>
  }
  Actor <|.. AnonymousActor
  Actor <|.. PersonActor
  Actor <|.. AdminActor
  Actor <|.. SystemActor
  class CurrentCall {
    +Actor actor
    +CommandId? commandId
    +Instant occurredAt
    +String? requestHash
  }
  CurrentCall --> Actor
```

- `own` is each kind's own permissions, listed in code. A person's roles add the rest, per account.
- `CurrentCall` is filled by Spring Security's filter for a request, by `Listening` for a listener and
  by `Jobs` for a job, and read wherever it's needed.
