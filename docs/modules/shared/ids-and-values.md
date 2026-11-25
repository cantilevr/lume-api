# Ids and values

```mermaid
classDiagram
  class AccountId {
    <<value class>>
    +UUID value
    +new()$ AccountId
  }
  class PersonId {
    <<value class>>
    +UUID value
    +new()$ PersonId
  }
  class CommandId {
    <<value class>>
    +UUID value
  }
  class Email {
    <<value class>>
    +String value
    +of(raw)$ Email
  }
  class Language {
    <<enum>>
    PT
    EN
  }
  class Module {
    <<enum>>
    ACCOUNT
    IDENTITY
    NOTIFICATION
    CELLAR
    MENU
    and the other products
    +String key
    +Boolean isProduct
  }
  class FileKey {
    <<value class>>
    +String value
  }
```

- Ids are value classes over a UUID; `new()` makes a UUIDv7.
- An id's `toString()` prints its kind and its UUID, such as `account:0193...`: the class name without
  `Id`, in kebab-case. JSON, jOOQ, paths and URLs use `.value` (see `patterns/logging.md`).
- `Email` is trimmed and lowercased, at most 254 characters, with a light format check. Its
  `toString()` prints `Email(***)`.
- `Module.key` is the lowercase name, such as `restaurant-apps`. `isProduct` marks the products; the
  others (`account`, `identity`, `notification`) always run.
