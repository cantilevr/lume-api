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
  class Permission {
    <<data class>>
    +Module module
    +String resource
    +String verb
    +String key
  }
  class Dispatcher {
    +send(command Command~R~) R
    +ask(query Query~R~) R
  }
  class PermissionGate {
    <<interface>>
    +allows(actor, account, permission) Boolean
  }
  class ProductGate {
    <<interface>>
    +hasProduct(account, product) Boolean
  }
  Dispatcher ..> CommandUseCase : finds by the command's type
  Dispatcher ..> QueryUseCase : finds by the query's type
  Dispatcher ..> PermissionGate : implemented by identity
  Dispatcher ..> ProductGate : implemented by account
  Dispatcher ..> ForAccount : reads the account
  Dispatcher ..> CommandLog : claims
```

- A command or query object implements `Command<R>` or `Query<R>`, naming its result's type, and
  `ForAccount` when it's about an account.
- A use case implements exactly one of `CommandUseCase` or `QueryUseCase`, so a query can never be
  sent with `send`.
- At startup the dispatcher maps each command and query type to its use case, read from the type
  argument each use case declares (`CommandUseCase<ChangeAccountDetails.Command, ...>`) with Spring's
  `ResolvableType`, together with its result type. It refuses to start if a type has none, or two.
- Before claiming, the dispatcher hashes the command as built (its value types applied), written as
  JSON with its fields in alphabetical order, with its name, using SHA-256.
- A finished command's result is stored as JSON. A retry reads it back as the use case's result type,
  so a retry's answer can't be told from the first.
