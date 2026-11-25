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
- At startup the dispatcher maps each command and query type to its use case, and refuses to start
  if a type has none, or two.
