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
  class SessionId {
    <<value class>>
    +UUID value
  }
  PersonActor --> SessionId
  Actor <|.. AnonymousActor
  Actor <|.. PersonActor
  Actor <|.. AdminActor
  Actor <|.. SystemActor
  class CurrentCall {
    +Actor actor
    +CommandId? commandId
    +Instant occurredAt
    +Actor? causedBy
    +CommandId? causedByCommand
  }
  CurrentCall --> Actor
  class CallFilter {
    +doFilter(request, response, chain)
  }
  CallFilter ..> CurrentCall : binds it around the request
  class ActorAuthentication {
    +Actor actor
  }
  CallFilter ..> ActorAuthentication : reads the actor from
```

- `PersonActor` carries the session that made the request, so signing out ends exactly that one.
  `SessionId` lives here, in `platform.security`, beside the actors, since `platform` depends only on
  `shared`; `identity` uses it from here.
- For a listener's command, `actor` is the `SystemActor`, which the permission check uses,
  `causedBy` is the actor who caused the event, which the log and event headers use, and
  `causedByCommand` the command that published it, which the log records as `caused_by`.
- An actor is written into an event's header as JSON with its `kind`: `anonymous`, `person`, `admin`
  or `system`, as in the command log. Its permissions aren't written.
- `own` is each kind's own permissions, listed in code. A person's roles add the rest, per account.
  Each list is empty until the modules that bring those use cases fill it.
- `CurrentCall` is held in a Java `ScopedValue` (Java 25): bound around the work it belongs to,
  readable anywhere inside, unchangeable partway, and gone when the work ends, so it can never leak
  into another request.
- `CurrentCall` is bound by `CallFilter` for a request, by `Listening` for a listener and by `Jobs`
  for a job, and read wherever it's needed.
- Spring Security's filters put the actor they found in its security context as an
  `ActorAuthentication`. With no credentials there is none, or Spring Security's own anonymous
  authentication, and the actor is `AnonymousActor`. Any other authentication is a bug: `CallFilter` throws,
  and `RequestBoundary` logs it and answers 500 `server.error`.
- `CallFilter` runs right after Spring Security's chain, and binds `CurrentCall` around the rest of
  the request: the actor; the command id from `Idempotency-Key`, if sent; and when it happened, from
  `Lume-Occurred-At` within its limits, or now. A key that isn't a UUID (in its 8-4-4-4-12 form) is
  refused with a 400, `request.idempotency_key.invalid`; any UUID version is accepted. A
  `Lume-Occurred-At` that isn't an ISO-8601 instant, is in the future, or is more than 7 days old is
  refused with a 400, `command.occurred_at.invalid`. `CallFilter` writes these problems itself, through
  `Problems.answer`, as `ProblemHandler` would, with the request's path as `instance`, since a
  filter's failures don't reach it. A missing key is refused later,
  by the dispatcher, when a command that names its account has none and its actor isn't the
  `SystemActor`; for System, a job's command, the dispatcher makes one.
- Until `identity` declares its chains, `platform`'s fallback chain lets every request through with
  no actor: no CSRF, sessions, login or headers. It's a bean only while no module declares a
  `SecurityFilterChain`. Spring Boot's generated user is turned off.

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
- `allows` takes no account for a use case outside any account. `PermissionGate` decides alone,
  `own` included: the dispatcher doesn't read `own` itself.
- A product's use case without an account is refused with `product.off`.
- Until a module provides the real one, `platform`'s defaults answer: `DenyingPermissionGate` allows
  nothing and grants nothing, and `NoProductGate` says no account has any product. Each is a bean
  only when no module declares its own, so the API starts before `identity` and `account` exist.
  They're declared in `SecurityDefaults`, an auto-configuration, with the fallback chain.
