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
  class PermissionGate
  class ProductGate
  Dispatcher ..> CommandUseCase : finds by the command's type
  Dispatcher ..> QueryUseCase : finds by the query's type
  Dispatcher ..> PermissionGate : see security
  Dispatcher ..> ProductGate : see security
  Dispatcher ..> ForAccount : reads the account
  Dispatcher ..> CommandLog : claims, finishes, releases
  Dispatcher ..> CommandJson : hashes, stores and reads results
  Dispatcher ..> RunningCommand : binds around the use case
```

- A command or query object implements `Command<R>` or `Query<R>`, naming its result's type, and
  `ForAccount` when it's about an account.
- A use case implements exactly one of `CommandUseCase` or `QueryUseCase`, so a query can never be
  sent with `send`. The dispatcher refuses to start on one that implements both, or neither.
- At startup the dispatcher maps each command and query type to its use case, read from the type
  argument each use case declares (`CommandUseCase<ChangeAccountDetails.Command, ...>`) with Spring's
  `ResolvableType`, together with its result type. It refuses to start if a use case's type can't be
  resolved, or if a type has two use cases.
- Before running a use case, the dispatcher reads `CurrentCall`'s actor and asks `PermissionGate`,
  for the command's account if it's `ForAccount` or for none, refusing with a 403 `access.denied`; then,
  when the permission's module is a product, `ProductGate`, refusing with a 403 `product.off`. A
  command type with no use case is a bug, answered 500.
- `permissions` is every use case's permission, and `permissionOf(type)` the permission of the use
  case that takes a type, for the spec (see `web/openapi.md`).
- After the checks, a command that names its account takes its id from `CurrentCall`. With none, the
  dispatcher makes a UUIDv7 if the actor is the `SystemActor`, and otherwise refuses with a 400,
  `request.idempotency_key.missing` (a `Malformed` refusal). A command that doesn't name its account
  always runs under a fresh id, and isn't claimed.
- Before claiming, the dispatcher hashes the command as built (its value types applied), written as
  JSON with its fields in alphabetical order, with its name, using SHA-256.
- It answers from the claim (see `patterns/commands.md`, Idempotency): `New` runs the use case;
  `Running` is a 409 `command.in_progress` with `Retry-After: 1`; `Written` a 409
  `command.already_done`; `Reused` a 422 `command.id_reused`; `Done` the stored result.
- It runs the use case inside a `RunningCommand`, so the writing transaction logs it (see
  `command-log.md`). If the use case fails, it releases the claim; if it returns, it finishes it.
- A finished command's result is stored as JSON. A retry reads it back as the use case's result type,
  so a retry's answer can't be told from the first.
