# Actors, permissions and the current call

```mermaid
classDiagram
  class Actor {
    <<sealed interface>>
  }
  class AnonymousActor {
    <<object>>
  }
  class PersonActor {
    +PersonId person
    +SessionId session
  }
  class AgentActor {
    +PersonId person
    +AccountId account
    +ConnectionId connection
    +OAuthClientId client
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
  class ConnectionId {
    <<value class>>
    +UUID value
  }
  class OAuthClientId {
    <<value class>>
    +UUID value
  }
  PersonActor --> SessionId
  AgentActor --> ConnectionId
  AgentActor --> OAuthClientId
  Actor <|.. AnonymousActor
  Actor <|.. PersonActor
  Actor <|.. AgentActor
  Actor <|.. AdminActor
  Actor <|.. SystemActor
  class CurrentCall {
    +Actor actor
    +CommandId? commandId
    +Instant occurredAt
    +Actor? causedBy
    +CommandId? causedByCommand
    +String? job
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
- `AgentActor` is a customer's own agent, connected through `identity`'s OAuth (see
  `modules/identity/security.md`): the person who connected it, the one account the connection is
  for, the connection, and the client it was made with. It acts only in that account, never outside
  one. `ConnectionId` and `OAuthClientId` live here beside `SessionId`, for the same reason.
- For a listener's command, `actor` is the `SystemActor`, which the permission check uses,
  `causedBy` is the actor who caused the event, which the log and event headers use, and
  `causedByCommand` the command that published it, which the log records as `caused_by`.
- An actor is written into an event's header as JSON with its `kind`: `anonymous`, `person`,
  `agent`, `admin` or `system`, as in the command log. An agent's also holds its `person`, `account`,
  `connection` and `client`.
- An actor carries no permissions. What each kind holds of its own is in `PermissionCatalogue` (below),
  since the modules declare it and `platform` can't depend on them. A person's roles add the rest, per
  account.
- `CurrentCall` is held in a Java `ScopedValue` (Java 25): bound around the work it belongs to,
  readable anywhere inside, unchangeable partway, and gone when the work ends, so it can never leak
  into another request.
- `CurrentCall` is bound by `CallFilter` for a request, by `Listening` for a listener and by `Jobs`
  for a job, and read wherever it's needed. `job` is the job's lock name, set only by `Jobs`, so the
  dispatcher knows a job's command, which it doesn't check for the product.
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
- `identity` declares the security chains (see `modules/identity/security.md`). Spring Boot's
  generated user is turned off.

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
  class DeclaredPermissions {
    <<interface>>
    +Set~Permission~ roles
    +Set~Permission~ anonymous
    +Set~Permission~ person
    +Set~Permission~ admin
    +Set~Permission~ system
    +Set~Permission~ agents
  }
  class PermissionCatalogue {
    <<component>>
    +Set~Permission~ roles
    +Set~Permission~ declared
    +Set~Permission~ heldOutsideAccounts
    +Set~Permission~ openToAgents
    +own(actor) Set~Permission~
  }
  class Dispatcher
  Dispatcher ..> PermissionGate : implemented by identity
  Dispatcher ..> ProductGate : implemented by account
  PermissionCatalogue --> "*" DeclaredPermissions : every module's
  IdentityApiImpl ..|> PermissionGate
  IdentityApiImpl ..> PermissionCatalogue
```

- `Permission` is `<module>:<resource>:<verb>`, its `key`, such as `account:details:change` (see
  `patterns/permissions.md`).
- The dispatcher asks `PermissionGate` whether the actor may use the use case's permission in that
  account, and `ProductGate` whether the account has the permission's module on, when it's a product.
- `granted` answers every permission the actor's role grants in the account, spelled out: `OWNER`'s
  "every permission" becomes the list of every role permission the modules declare. Admin, system and
  person permissions are never in it, since no role holds them.
- `allows` takes no account for a use case outside any account. `PermissionGate` decides alone, an
  actor's own permissions included: the dispatcher doesn't read the catalogue itself.
- Each module declares its permissions as a `DeclaredPermissions` bean (see `patterns/permissions.md`):
  those its roles may grant, and those each kind of actor holds of its own. Each set is empty unless
  the module overrides it.
- `PermissionCatalogue` collects every module's: `roles` is the union of their role permissions,
  `declared` every permission any module declares, for the spec's `Permission` enum, and
  `own(actor)` the union of what that actor's kind holds; a person's also holds the anonymous ones, so
  signing in never loses what an anonymous caller may do. `heldOutsideAccounts` is that person's set,
  which `own` answers for any `PersonActor`, and which the public spec publishes (see
  `web/openapi.md`). The catalogue refuses to start when a role permission is
  also a person, admin or system permission, since no role ever holds those.
- A module's `agents` are the role permissions it opens to agents; `openToAgents` is their union.
  The catalogue refuses to start when one of them isn't also in `roles`: an agent only ever holds
  what a role grants. A permission a module doesn't list is closed to agents, so a new permission
  starts closed. `own(agent)` is empty: an agent holds nothing of its own, not even the anonymous
  permissions, since it only ever acts in its account.
- For an `AgentActor`, `allows` grants a permission when all of these hold, read on every check: the
  account is the agent's own; the permission is in `openToAgents`; and the person's role in that
  account grants both the permission and `identity:agents:connect`. So an agent loses a permission
  the moment its person's role does, and everything once the person may no longer connect agents or
  has left the account. `granted(agent, account)` answers the role's grants limited to
  `openToAgents`, and nothing when the account isn't the agent's or the role no longer grants
  `identity:agents:connect`.
- A job's command has no product check: the job picks its accounts itself (see `patterns/tenancy.md`).
- A product's use case without an account, such as Cellar's public queries, which name an address,
  has no product check from the machinery: the use case makes it itself (see `command/dispatcher.md`).
- `identity` provides `PermissionGate`, and `account` provides `ProductGate`.
