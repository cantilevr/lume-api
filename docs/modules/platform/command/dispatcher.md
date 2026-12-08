# Use cases and the dispatcher

```mermaid
classDiagram
  class Command~R~ {
    <<interface>>
  }
  class Query~R~ {
    <<interface>>
  }
  class ForAccount {
    <<interface>>
    +AccountId account
  }
  class UseCase~I, R~ {
    <<interface>>
    +Permission permission
    +execute(input I) R
  }
  class CommandUseCase~C, R~ {
    <<interface>>
  }
  class QueryUseCase~Q, R~ {
    <<interface>>
  }
  UseCase <|-- CommandUseCase
  UseCase <|-- QueryUseCase
  class CommandId {
    <<value class>>
    +UUID value
  }
  class Dispatcher {
    +send(command Command~R~) R
    +ask(query Query~R~) R
  }
  class UseCaseRoutes {
    +permissions Set~Permission~
    +permissionOf(type) Permission?
    +routeFor(input, kind) Route
  }
  class Route {
    +useCase UseCase
    +resultType ResolvableType
    +execute(input) R
  }
  class Admission {
    +admit(permission, input)
  }
  class CommandClaims {
    +run(route, command, account, work) R
  }
  class PermissionGate
  class ProductGate
  Dispatcher --> UseCaseRoutes : finds the route
  Dispatcher --> Admission : admits
  Dispatcher --> CommandClaims : claims a command that names its account
  Dispatcher --> UseCaseObservations : observes, see observability
  Dispatcher ..> RunningCommand : binds around the use case
  UseCaseRoutes --> Route
  Route ..> CommandUseCase : by the command's type
  Route ..> QueryUseCase : by the query's type
  Admission ..> PermissionGate : see security
  Admission ..> ProductGate : see security
  Admission ..> ForAccount : reads the account
  CommandClaims ..> CommandLog : claims, finishes
  CommandClaims ..> CommandJson : hashes, stores and reads answers
```

- `Dispatcher` is the recipe: it checks it isn't inside a running command, finds the route, and
  inside the use case's observation admits the call, then runs it, through `CommandClaims` when the
  command names its account. Each step is its own class: `UseCaseRoutes` maps types to use cases,
  `Admission` asks the gates, `CommandClaims` holds idempotency through the command log.
- A command or query object implements `Command<R>` or `Query<R>`, naming its result's type, and
  `ForAccount` when it's about an account.
- A use case implements exactly one of `CommandUseCase` or `QueryUseCase`, so a query can never be
  sent with `send`. `UseCaseRoutes` refuses to start on one that implements both, or neither.
- At startup `UseCaseRoutes` maps each command and query type to its use case, read from the type
  argument each use case declares (`CommandUseCase<ChangeAccountDetails.Command, ...>`) with Spring's
  `ResolvableType`, together with its result type. It refuses to start if a use case's type can't be
  resolved, or if a type has two use cases.
- Before running a use case, `Admission` reads `CurrentCall`'s actor and asks `PermissionGate`,
  for the command's account if it's `ForAccount` or for none, refusing with a 403 `access.denied`, or a
  401 `auth.required` when the actor is the `AnonymousActor`, who sent no credentials; then,
  when the permission's module is a product and the call isn't a job's, `ProductGate`, refusing with a
  403 `product.off`, or skipping a listener's command quietly. A job's command isn't checked: the job
  picks its accounts itself (see `patterns/tenancy.md`); `CurrentCall.job` marks a job's call. A
  product's command or query that isn't `ForAccount`, such as Cellar's public queries, which name an
  address, has no account to check, so `Admission` skips the product check, and the use case makes it
  itself, as `cellar`'s `SellerReader` does, answering 404. This changes `Admission`, which
  refused such a query with `product.off`; `DispatcherTest` covers both. A
  command type with no use case is a bug, answered 500.
- `UseCaseRoutes`' `permissions` is every use case's permission, and `permissionOf(type)` the permission of the use
  case that takes a type, for the spec (see `web/openapi.md`).
- `send` fails at once when it's called inside a running command or an open transaction: its claim
  would join that transaction, and its writing transaction would mark the other command's row.
  Commands are sent only by controllers, listeners and jobs, which hold neither.
- After the checks, a command that names its account takes its id from `CurrentCall`. With none,
  `CommandClaims` makes a UUIDv7 if the actor is the `SystemActor`, and otherwise refuses with a 400,
  `request.idempotency_key.missing` (a `Malformed` refusal). A command that doesn't name its account
  isn't claimed. It runs under `CurrentCall`'s id when a listener sent it (the call has `causedBy`),
  and otherwise under a fresh id, so a request's `Idempotency-Key` is ignored. The dispatcher binds `CurrentCall` again with
  the id it chose, around the use case, so the command's events name it in their header.
- Before claiming, `CommandClaims` hashes the command as built (its value types applied), written as
  JSON with its fields in alphabetical order, with its name, using SHA-256.
- `CommandClaims` answers from the claim (see `command-log.md`): `New` runs the use case; `Running` is a 409
  `command.in_progress`; `Written` a 409 `command.already_done`; `Reused` a 422
  `command.id_reused`; `Done` the stored answer.
- It binds a `RunningCommand` only around the use case's `execute`, so its writing transaction marks the row (see
  `command-log.md`). When the use case returns, or refuses, `CommandClaims` stores the answer with `finish`. When
  it refuses with `Unavailable`, it releases the claim, so a retry runs it again at once. When it
  refuses with `TryLater`, or fails any other way, it leaves the row running, for a retry to take
  over.
- An answer is stored as JSON: a result, or a refusal with its code, params and field errors. A retry
  reads a result back as the use case's result type, so a retry's answer can't be told from the
  first; a stored refusal is thrown again. A result that no longer reads, after a deploy changed its
  type, is answered as `command.already_done`.
