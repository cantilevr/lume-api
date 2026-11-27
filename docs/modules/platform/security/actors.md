# Actors, permissions and the current call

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
    +SessionId session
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
    +Actor? causedBy
  }
  CurrentCall --> Actor
  class CallFilter {
    +doFilter(request, response, chain)
  }
  CallFilter ..> CurrentCall : binds it around the request
```

- `PersonActor` carries the session that made the request, so signing out ends exactly that one.
- For a listener's command, `actor` is the `SystemActor`, which the permission check uses, and
  `causedBy` is the actor who caused the event, which the log and event headers use.
- `own` is each kind's own permissions, listed in code. A person's roles add the rest, per account.
- `CurrentCall` is held in a Java `ScopedValue` (Java 25): bound around the work it belongs to,
  readable anywhere inside, unchangeable partway, and gone when the work ends, so it can never leak
  into another request.
- `CurrentCall` is filled by Spring Security's filter for a request, by `Listening` for a listener and
  by `Jobs` for a job, and read wherever it's needed.
- `CallFilter` runs right after Spring Security has found the actor, and binds `CurrentCall` around
  the rest of the request: the actor; the command id from `Idempotency-Key`, if sent; and when it
  happened, from `Lume-Occurred-At` within its limits, or now. A key that isn't a UUID is refused
  with `request.idempotency_key.invalid`; any UUID version is accepted. A missing key is refused
  later, by the dispatcher, when a command that names its account has none.

## Permissions and the gates

```mermaid
classDiagram
  class Permission {
    <<data class>>
    +Module module
    +String resource
    +String verb
    +String key
  }
  class PermissionGate {
    <<interface>>
    +allows(actor, account, permission) Boolean
    +granted(actor, account) Set~Permission~
  }
  class ProductGate {
    <<interface>>
    +hasProduct(account, product) Boolean
  }
  class Dispatcher
  Dispatcher ..> PermissionGate : implemented by identity
  Dispatcher ..> ProductGate : implemented by account
```

- `Permission` is `<module>:<resource>:<verb>`, its `key`, such as `account:details:change` (see
  `patterns/permissions.md`).
- The dispatcher asks `PermissionGate` whether the actor may use the use case's permission in that
  account, and `ProductGate` whether the account has the permission's module on, when it's a product.
- `granted` answers every permission the actor's role grants in the account, spelled out: `OWNER`'s
  "every permission" becomes the list of every role permission the modules declare. Admin, system and
  person permissions are never in it, since no role holds them.
- Until a module provides the real one, `platform`'s defaults answer: `DenyingPermissionGate` allows
  nothing and grants nothing, and `NoProductGate` says no account has any product. Each is a bean
  only when no module declares its own, so the API starts before `identity` and `account` exist.
